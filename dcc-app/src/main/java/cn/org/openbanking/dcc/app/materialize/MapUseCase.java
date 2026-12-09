package cn.org.openbanking.dcc.app.materialize;

import cn.org.openbanking.dcc.app.IdGenerator;
import cn.org.openbanking.dcc.app.ddl.DdlScriptUseCase;
import cn.org.openbanking.dcc.app.platform.UsageRecorder;
import cn.org.openbanking.dcc.domain.artifact.ArtifactStore;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.materialize.FieldMapping;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationHash;
import cn.org.openbanking.dcc.domain.materialize.MaterializationStore;
import cn.org.openbanking.dcc.domain.materialize.OmittedField;
import cn.org.openbanking.dcc.domain.materialize.TablePlacement;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Loads a frozen entity version plus its dictionary constraints, then saves an L3 projection. */
public class MapUseCase {

    public static final String DEFAULT_DIALECT = Materialization.DEFAULT_DIALECT;

    public record MappingCommand(String fieldCode, String targetField, Integer length, Integer precision,
                                 Integer scale, Masking masking, Boolean nullable) {
    }

    public record OmittedCommand(String fieldCode, String reason) {
    }

    public record Command(String entityCode, String entityVersion, String applicationCode, TargetKind targetKind,
                          String targetName, List<MappingCommand> fieldMappings,
                          List<OmittedCommand> omittedFields, String dialectCode, TablePlacement placement) {

        public Command(String entityCode, String entityVersion, String applicationCode, TargetKind targetKind,
                       String targetName, List<MappingCommand> fieldMappings,
                       List<OmittedCommand> omittedFields) {
            this(entityCode, entityVersion, applicationCode, targetKind, targetName, fieldMappings, omittedFields,
                    DEFAULT_DIALECT, null);
        }

        public Command(String entityCode, String entityVersion, String applicationCode, TargetKind targetKind,
                       String targetName, List<MappingCommand> fieldMappings,
                       List<OmittedCommand> omittedFields, TablePlacement placement) {
            this(entityCode, entityVersion, applicationCode, targetKind, targetName, fieldMappings, omittedFields,
                    DEFAULT_DIALECT, placement);
        }

        public Command(String entityCode, String entityVersion, String applicationCode, TargetKind targetKind,
                       String targetName, List<MappingCommand> fieldMappings,
                       List<OmittedCommand> omittedFields, String dialectCode) {
            this(entityCode, entityVersion, applicationCode, targetKind, targetName, fieldMappings, omittedFields,
                    dialectCode, null);
        }
    }

    public record Artifact(String kind, String ref, String contentHash) {
    }

    public record Result(String materializationId, List<Artifact> artifacts) {
    }

    private final EntityRepository entities;
    private final DictionaryRepository dictionaries;
    private final MaterializationStore store;
    private final ArtifactStore artifacts;
    private final TenantProvider tenants;
    private final IdGenerator ids;
    private final MaterializationHasher hashes;
    private final DdlScriptUseCase ddlScripts;
    private final UsageRecorder usage;

    public MapUseCase(EntityRepository entities, DictionaryRepository dictionaries, MaterializationStore store,
                      ArtifactStore artifacts, TenantProvider tenants) {
        this(entities, dictionaries, store, artifacts, tenants, () -> UUID.randomUUID(),
                MaterializationHasher.DEFAULT, null);
    }

    public MapUseCase(EntityRepository entities, DictionaryRepository dictionaries, MaterializationStore store,
                      ArtifactStore artifacts, TenantProvider tenants, IdGenerator ids) {
        this(entities, dictionaries, store, artifacts, tenants, ids, MaterializationHasher.DEFAULT, null);
    }

    public MapUseCase(EntityRepository entities, DictionaryRepository dictionaries, MaterializationStore store,
                      ArtifactStore artifacts, TenantProvider tenants, IdGenerator ids, MaterializationHasher hashes) {
        this(entities, dictionaries, store, artifacts, tenants, ids, hashes, null);
    }

    public MapUseCase(EntityRepository entities, DictionaryRepository dictionaries, MaterializationStore store,
                      ArtifactStore artifacts, TenantProvider tenants, IdGenerator ids, MaterializationHasher hashes,
                      DdlScriptUseCase ddlScripts) {
        this(entities, dictionaries, store, artifacts, tenants, ids, hashes, ddlScripts, UsageRecorder.none());
    }

    public MapUseCase(EntityRepository entities, DictionaryRepository dictionaries, MaterializationStore store,
                      ArtifactStore artifacts, TenantProvider tenants, IdGenerator ids, MaterializationHasher hashes,
                      DdlScriptUseCase ddlScripts, UsageRecorder usage) {
        this.entities = entities;
        this.dictionaries = dictionaries;
        this.store = store;
        this.artifacts = artifacts;
        this.tenants = tenants;
        this.ids = ids;
        this.hashes = hashes;
        this.ddlScripts = ddlScripts;
        this.usage = usage;
    }

    @Transactional
    public Result execute(Command command) {
        require(command.entityCode(), "entityCode");
        require(command.entityVersion(), "entityVersion");
        require(command.applicationCode(), "applicationCode");
        require(command.targetName(), "targetName");
        if (command.targetKind() == null) {
            throw new ValidationFailedException("targetKind is required", "targetKind");
        }

        Code entityCode = new Code(command.entityCode());
        SemVer version = SemVer.parse(command.entityVersion());
        Code application = new Code(command.applicationCode());
        var entity = entities.find(entityCode, version)
                .orElseThrow(() -> new NotFoundException(
                        "Entity version not found: " + entityCode.value() + "@" + version));
        for (var field : entity.fields()) {
            if (field.dictionaryCode() != null
                    && dictionaries.findByCode(field.dictionaryCode()).isEmpty()) {
                throw new NotFoundException("Dictionary item not found: " + field.dictionaryCode().value());
            }
        }

        List<FieldMapping> mappings = (command.fieldMappings() == null ? List.<MappingCommand>of()
                : command.fieldMappings()).stream()
                .map(this::mapping).toList();
        List<OmittedField> omissions = (command.omittedFields() == null ? List.<OmittedCommand>of()
                : command.omittedFields()).stream()
                .map(item -> new OmittedField(new Code(require(item.fieldCode(), "fieldCode")),
                        require(item.reason(), "reason")))
                .toList();

        Optional<Materialization> existing = store.findByTarget(application, command.targetKind(),
                command.targetName());
        Materialization previous = existing.orElse(null);
        // An omitted dialect/placement inherits the existing target; only a new target falls back to the default.
        String dialectCode = normalizeDialect(command.dialectCode(),
                previous == null ? DEFAULT_DIALECT : previous.dialectCode());
        TablePlacement placement = command.placement() == null && previous != null
                ? previous.placement() : command.placement();
        Materialization saved;
        if (previous != null) {
            if (!previous.entityCode().equals(entityCode) || previous.entityVersion().compareTo(version) >= 0) {
                throw new cn.org.openbanking.dcc.domain.materialize.TargetDuplicateException(
                        application, command.targetKind(), command.targetName());
            }
            saved = Materialization.upgrade(previous.id(), entityCode, version, application,
                    command.targetKind(), command.targetName(), mappings, omissions, placement, dialectCode,
                    (code, entityVersion) -> entities.find(code, entityVersion));
            saved = store.update(saved);
        } else {
            Materialization materialization = Materialization.create(ids.next(), entityCode, version, application,
                    command.targetKind(), command.targetName(), mappings, omissions, placement, dialectCode,
                    (code, entityVersion) -> entities.find(code, entityVersion), store);
            saved = store.save(materialization);
        }

        if (ddlScripts != null && command.targetKind() == TargetKind.TABLE) {
            if (previous == null) {
                ddlScripts.recordCreate(entity, saved);
            } else {
                LogicalEntity from = entities.find(previous.entityCode(), previous.entityVersion())
                        .orElseThrow(() -> new ValidationFailedException(
                                "Previous entity version not found: " + previous.entityCode().value()
                                        + "@" + previous.entityVersion(), "entityVersion"));
                ddlScripts.recordUpgrade(from, previous, entity, saved);
            }
        }
        MaterializationHash.Fingerprint fingerprint = hashes.of(saved);
        artifacts.deleteByMaterialization(saved.id());
        artifacts.save(cn.org.openbanking.dcc.domain.artifact.Artifact.create(ids.next(), tenants.current(),
                saved.id(), saved.targetKind(), fingerprint.ref(), fingerprint.contentHash(), Instant.now()));

        Result result = new Result(saved.id().toString(),
                List.of(new Artifact(saved.targetKind().name(), fingerprint.ref(), fingerprint.contentHash())));
        usage.record(UsageRecorder.MAP);
        return result;
    }

    private FieldMapping mapping(MappingCommand command) {
        Masking masking = command.masking();
        if (masking != null) {
            try {
                masking = Masking.valueOf(command.masking().name().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new ValidationFailedException("Invalid masking: " + command.masking(), "masking");
            }
        }
        return FieldMapping.of(new Code(require(command.fieldCode(), "fieldCode")),
                require(command.targetField(), "targetField"), command.length(), command.precision(),
                command.scale(), masking, command.nullable());
    }

    private static String require(String value, String path) {
        if (value == null || value.isBlank()) {
            throw new ValidationFailedException(path + " is required", path);
        }
        return value.trim();
    }

    private static String normalizeDialect(String requested, String fallback) {
        String dialect = requested == null || requested.isBlank() ? fallback : requested.trim();
        return dialect == null || dialect.isBlank()
                ? DEFAULT_DIALECT : dialect.toUpperCase(Locale.ROOT);
    }
}
