package cn.org.openbanking.dcc.infra.persistence;

import cn.org.openbanking.dcc.domain.materialize.EntityReader;
import cn.org.openbanking.dcc.domain.model.DictionaryConstraint;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.EntityView;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import cn.org.openbanking.dcc.infra.persistence.entity.EntityFieldProjectionEntity;
import cn.org.openbanking.dcc.infra.persistence.entity.LogicalEntityRow;
import cn.org.openbanking.dcc.infra.persistence.entity.LogicalEntityVersionEntity;
import cn.org.openbanking.dcc.infra.persistence.mapper.SnapshotCodec;
import cn.org.openbanking.dcc.infra.persistence.repo.ConceptJpaRepository;
import cn.org.openbanking.dcc.infra.persistence.repo.DictionaryJpaRepository;
import cn.org.openbanking.dcc.infra.persistence.repo.EntityVersionJpaRepository;
import cn.org.openbanking.dcc.infra.persistence.repo.FieldProjectionJpaRepository;
import cn.org.openbanking.dcc.infra.persistence.repo.LogicalEntityJpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** L2 snapshot store and the three read-only upstream ports the domain requires. */
@Repository
public class JpaEntityRepository implements EntityRepository, EntityReader {

    private final LogicalEntityJpaRepository identities;
    private final EntityVersionJpaRepository versions;
    private final FieldProjectionJpaRepository projections;
    private final ConceptJpaRepository concepts;
    private final DictionaryJpaRepository dictionaries;
    private final ReferenceProjection references;
    private final SnapshotCodec codec;
    private final TenantProvider tenants;

    public JpaEntityRepository(LogicalEntityJpaRepository identities, EntityVersionJpaRepository versions,
                               FieldProjectionJpaRepository projections, ConceptJpaRepository concepts,
                               DictionaryJpaRepository dictionaries, ReferenceProjection references,
                               SnapshotCodec codec, TenantProvider tenants) {
        this.identities = identities;
        this.versions = versions;
        this.projections = projections;
        this.concepts = concepts;
        this.dictionaries = dictionaries;
        this.references = references;
        this.codec = codec;
        this.tenants = tenants;
    }

    @Override
    public Optional<LifecycleStatus> conceptStatus(Code conceptCode) {
        return concepts.findByTenantIdAndCode(tenants.current().value(), conceptCode.value())
                .map(row -> LifecycleStatus.valueOf(row.getStatus()));
    }

    @Override
    public Optional<DictionaryConstraint> dictionary(Code dictionaryCode) {
        return dictionaries.findByTenantIdAndCode(tenants.current().value(), dictionaryCode.value())
                .map(row -> new DictionaryConstraint(new Code(row.getCode()), DataType.valueOf(row.getDataType()),
                        row.isRequired(), row.getLength(), row.getPrecision(), row.getScale(),
                        Sensitivity.valueOf(row.getSensitivity()), LifecycleStatus.valueOf(row.getStatus())));
    }

    @Override
    public Optional<EntityView> entity(Code entityCode) {
        return identities.findByTenantIdAndCode(tenants.current().value(), entityCode.value()).map(row ->
                new EntityView(new Code(row.getCode()),
                        row.getExtendsCode() == null ? null : new Code(row.getExtendsCode()),
                        SemVer.parse(row.getCurrentVersion()), LifecycleStatus.valueOf(row.getStatus())));
    }

    @Override
    public Optional<LogicalEntity> read(Code entityCode, SemVer entityVersion) {
        return identities.findByTenantIdAndCode(tenants.current().value(), entityCode.value())
                .flatMap(identity -> versions.findByEntityIdAndVersion(identity.getId(), entityVersion.toString())
                        .map(version -> {
                            LogicalEntity restored = codec.readEntity(version.getContent());
                            if (!version.getContentHash().equals(restored.contentHash())) {
                                throw new ValidationFailedException("Entity version hash does not match its snapshot",
                                        "contentHash");
                            }
                            return withCurrentStatus(restored, identity);
                        }));
    }

    @Override
    public Optional<LogicalEntity> find(Code code, SemVer version) {
        return read(code, version);
    }

    @Override
    public Optional<LogicalEntity> findCurrent(Code code) {
        return identities.findByTenantIdAndCode(tenants.current().value(), code.value())
                .flatMap(row -> row.getCurrentVersion() == null
                        ? Optional.empty() : read(code, SemVer.parse(row.getCurrentVersion())));
    }

    @Override
    public List<LogicalEntity> versions(Code code) {
        return identities.findByTenantIdAndCode(tenants.current().value(), code.value())
                .map(identity -> versions.findByEntityId(identity.getId()).stream()
                        .map(version -> withCurrentStatus(codec.readEntity(version.getContent()), identity))
                        .sorted(Comparator.comparing(LogicalEntity::version))
                        .toList())
                .orElseGet(List::of);
    }

    /** Lifecycle status lives on the logical entity row; version snapshots must never be rewritten for it. */
    private static LogicalEntity withCurrentStatus(LogicalEntity restored, LogicalEntityRow identity) {
        if (identity.getCurrentVersion() == null
                || !identity.getCurrentVersion().equals(restored.version().toString())) {
            return restored;
        }
        LifecycleStatus current = LifecycleStatus.valueOf(identity.getStatus());
        if (current == restored.status()) {
            return restored;
        }
        return LogicalEntity.restore(restored.id(), restored.code(), restored.name(), restored.conceptCode(),
                restored.description(), restored.version(), current, restored.extendsCode().orElse(null),
                restored.fields(), restored.contentHash());
    }

    @Override
    public List<LogicalEntity> search(String query, int limit) {
        return SearchSupport.rank(query, identities.findAllByTenantId(tenants.current().value()), limit,
                LogicalEntityRow::getCode, LogicalEntityRow::getName, LogicalEntityRow::getDescription)
                .stream()
                .flatMap(row -> row.getCurrentVersion() == null
                        ? java.util.stream.Stream.empty() : read(new Code(row.getCode()),
                                SemVer.parse(row.getCurrentVersion())).stream())
                .toList();
    }

    /** Idempotent on content hash: identical content never creates another immutable version. */
    @Transactional
    public LogicalEntity save(LogicalEntity entity) {
        UUID tenantId = tenants.current().value();
        String requestedVersion = entity.version().toString();
        LogicalEntityRow row = identities.findByTenantIdAndCode(tenantId, entity.code().value()).orElse(null);
        if (row == null) {
            row = new LogicalEntityRow(entity.id(), tenantId, entity.code().value(), entity.conceptCode().value(),
                    entity.name(), entity.description(), entity.extendsCode().map(Code::value).orElse(null),
                    entity.status().name(), requestedVersion);
            identities.saveAndFlush(row);
        } else {
            row.setConceptCode(entity.conceptCode().value());
            row.setName(entity.name());
            row.setDescription(entity.description());
            row.setExtendsCode(entity.extendsCode().map(Code::value).orElse(null));
            row.setStatus(entity.status().name());
        }

        UUID entityId = row.getId();
        Optional<LogicalEntityVersionEntity> byVersion = versions.findByEntityIdAndVersion(entityId, requestedVersion);
        String storedVersion;
        if (byVersion.isPresent()) {
            LogicalEntityVersionEntity stored = byVersion.get();
            if (!stored.getContentHash().equals(entity.contentHash())) {
                throw new ValidationFailedException("Version already persists different content: " + requestedVersion,
                        "version");
            }
            storedVersion = requestedVersion;
        } else {
            Optional<LogicalEntityVersionEntity> sameContent =
                    versions.findByEntityIdAndContentHash(entityId, entity.contentHash());
            if (sameContent.isPresent()) {
                storedVersion = sameContent.get().getVersion();
            } else {
                versions.saveAndFlush(new LogicalEntityVersionEntity(UUID.randomUUID(), entityId, requestedVersion,
                        codec.writeEntity(entity), entity.contentHash(), entity.status().name(), null, null));
                storedVersion = requestedVersion;
            }
        }
        row.setCurrentVersion(storedVersion);
        identities.flush();

        projections.deleteByEntityIdAndVersion(entityId, storedVersion);
        projections.flush();
        projections.saveAll(entity.fields().stream()
                .map(field -> new EntityFieldProjectionEntity(entityId, storedVersion, field.code().value(),
                        field.dictionaryCode() == null ? null : field.dictionaryCode().value(), field.required(),
                        field.identity(), field.sensitivity().name()))
                .toList());
        projections.flush();
        references.replaceEntityReferences(tenantId, entity.code().value(), entity);
        return entity;
    }
}
