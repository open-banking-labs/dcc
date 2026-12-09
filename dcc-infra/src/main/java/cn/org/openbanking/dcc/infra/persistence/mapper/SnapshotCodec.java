package cn.org.openbanking.dcc.infra.persistence.mapper;

import cn.org.openbanking.dcc.domain.materialize.FieldMapping;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationDigest;
import cn.org.openbanking.dcc.domain.materialize.OmittedField;
import cn.org.openbanking.dcc.domain.materialize.PartitionType;
import cn.org.openbanking.dcc.domain.materialize.Partitioning;
import cn.org.openbanking.dcc.domain.materialize.Sharding;
import cn.org.openbanking.dcc.domain.materialize.TablePlacement;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/** ADR-0008 snapshot codec: versioned, canonical JSON text; no Java serialization in the database. */
@Component
public class SnapshotCodec {

    public static final int SCHEMA_VERSION = 1;

    private final ObjectMapper mapper = new ObjectMapper();

    public String writeEntity(LogicalEntity entity) {
        List<FieldSnapshot> fields = entity.fields().stream().map(field -> new FieldSnapshot(
                field.code().value(), field.name(), code(field.dictionaryCode()), type(field.inlineType()),
                field.required(), field.length(), field.precision(), field.scale(), field.derivedExpression(),
                field.identity(), field.sensitivity().name(), field.description())).toList();
        return write(new EntitySnapshot(SCHEMA_VERSION, entity.id(), entity.code().value(), entity.name(),
                entity.conceptCode().value(), entity.description(), entity.version().toString(),
                entity.status().name(), code(entity.extendsCode().orElse(null)), fields, entity.contentHash()));
    }

    public LogicalEntity readEntity(String json) {
        EntitySnapshot snapshot = read(json, EntitySnapshot.class);
        if (snapshot.schemaVersion() != SCHEMA_VERSION) {
            throw new ValidationFailedException("Unsupported entity snapshot schema: " + snapshot.schemaVersion(),
                    "schemaVersion");
        }
        List<LogicalField> fields = snapshot.fields().stream().map(field -> LogicalField.restore(
                new Code(field.code()), field.name(), field.dictionaryCode() == null ? null : new Code(field.dictionaryCode()),
                field.inlineType() == null ? null : DataType.valueOf(field.inlineType()), field.required(),
                field.length(), field.precision(), field.scale(), field.derivedExpression(), field.identity(),
                Sensitivity.valueOf(field.sensitivity()), field.description())).toList();
        return LogicalEntity.restore(snapshot.id(), new Code(snapshot.code()), snapshot.name(),
                new Code(snapshot.conceptCode()), snapshot.description(), SemVer.parse(snapshot.version()),
                LifecycleStatus.valueOf(snapshot.status()),
                snapshot.extendsCode() == null ? null : new Code(snapshot.extendsCode()), fields,
                snapshot.contentHash());
    }

    public String writeMaterialization(Materialization materialization) {
        List<MappingSnapshot> mappings = materialization.fieldMappings().stream()
                .map(mapping -> new MappingSnapshot(mapping.fieldCode().value(), mapping.targetField(),
                        mapping.length(), mapping.precision(), mapping.scale(), mapping.masking().name(),
                        mapping.nullable()))
                .toList();
        List<OmittedSnapshot> omissions = materialization.omittedFields().stream()
                .map(omission -> new OmittedSnapshot(omission.fieldCode().value(), omission.reason()))
                .toList();
        MaterializationSnapshot snapshot = new MaterializationSnapshot(SCHEMA_VERSION, materialization.id(),
                materialization.entityCode().value(), materialization.entityVersion().toString(),
                materialization.applicationCode().value(), materialization.targetKind().name(),
                materialization.targetName(), mappings, omissions, materialization.dialectCode(),
                placement(materialization.placement()));
        return write(snapshot);
    }

    private static PlacementSnapshot placement(TablePlacement placement) {
        if (placement == null) {
            return null;
        }
        Sharding sharding = placement.sharding();
        Partitioning partitioning = placement.partitioning();
        return new PlacementSnapshot(
                sharding == null ? null : new ShardingSnapshot(sharding.databaseCount(),
                        sharding.tableCountPerDatabase(), sharding.keyField().value(), sharding.namePattern()),
                partitioning == null ? null : new PartitioningSnapshot(partitioning.keyField().value(),
                        partitioning.type().name(), partitioning.count(), partitioning.interval(),
                        partitioning.values()));
    }

    public Materialization readMaterialization(String json) {
        MaterializationSnapshot snapshot = read(json, MaterializationSnapshot.class);
        if (snapshot.schemaVersion() != SCHEMA_VERSION) {
            throw new ValidationFailedException("Unsupported materialization schema: " + snapshot.schemaVersion(),
                    "schemaVersion");
        }
        List<FieldMapping> mappings = snapshot.fieldMappings().stream()
                .map(mapping -> FieldMapping.of(new Code(mapping.fieldCode()), mapping.targetField(),
                        mapping.length(), mapping.precision(), mapping.scale(),
                        mapping.masking() == null ? null : Masking.valueOf(mapping.masking()), mapping.nullable()))
                .toList();
        List<OmittedField> omissions = snapshot.omittedFields().stream()
                .map(omission -> new OmittedField(new Code(omission.fieldCode()), omission.reason()))
                .toList();
        return Materialization.restore(snapshot.id(), new Code(snapshot.entityCode()),
                SemVer.parse(snapshot.entityVersion()), new Code(snapshot.applicationCode()),
                TargetKind.valueOf(snapshot.targetKind()), snapshot.targetName(), mappings, omissions,
                placement(snapshot.placement()), snapshot.dialectCode());
    }

    private static TablePlacement placement(PlacementSnapshot snapshot) {
        if (snapshot == null) {
            return null;
        }
        Sharding sharding = snapshot.sharding() == null ? null : new Sharding(snapshot.sharding().databaseCount(),
                snapshot.sharding().tableCountPerDatabase(), new Code(snapshot.sharding().keyField()),
                snapshot.sharding().namePattern());
        Partitioning partitioning = snapshot.partitioning() == null ? null : new Partitioning(
                new Code(snapshot.partitioning().keyField()),
                PartitionType.valueOf(snapshot.partitioning().type()), snapshot.partitioning().count(),
                snapshot.partitioning().interval(), snapshot.partitioning().values());
        return new TablePlacement(sharding, partitioning);
    }

    /** Kept for callers that only have the stored JSON: the digest is the projection's, not the text's. */
    public String materializationHash(String json) {
        return MaterializationDigest.of(readMaterialization(json));
    }

    private String write(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot write snapshot JSON", e);
        }
    }

    private <T> T read(String json, Class<T> type) {
        try {
            return mapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new ValidationFailedException("Corrupt snapshot JSON", "content");
        }
    }

    private static String code(Code code) {
        return code == null ? null : code.value();
    }

    private static String type(DataType type) {
        return type == null ? null : type.name();
    }

    public record EntitySnapshot(int schemaVersion, UUID id, String code, String name, String conceptCode,
                                 String description, String version, String status, String extendsCode,
                                 List<FieldSnapshot> fields, String contentHash) {
    }

    public record FieldSnapshot(String code, String name, String dictionaryCode, String inlineType,
                                boolean required, Integer length, Integer precision, Integer scale,
                                String derivedExpression, boolean identity, String sensitivity, String description) {
    }

    public record MaterializationSnapshot(int schemaVersion, UUID id, String entityCode, String entityVersion,
                                          String applicationCode, String targetKind, String targetName,
                                          List<MappingSnapshot> fieldMappings, List<OmittedSnapshot> omittedFields,
                                          String dialectCode, PlacementSnapshot placement) {
    }

    public record PlacementSnapshot(ShardingSnapshot sharding, PartitioningSnapshot partitioning) {
    }

    public record ShardingSnapshot(int databaseCount, int tableCountPerDatabase, String keyField,
                                   String namePattern) {
    }

    public record PartitioningSnapshot(String keyField, String type, Integer count, String interval,
                                       List<String> values) {
    }

    public record MappingSnapshot(String fieldCode, String targetField, Integer length, Integer precision,
                                  Integer scale, String masking, Boolean nullable) {
    }

    public record OmittedSnapshot(String fieldCode, String reason) {
    }
}
