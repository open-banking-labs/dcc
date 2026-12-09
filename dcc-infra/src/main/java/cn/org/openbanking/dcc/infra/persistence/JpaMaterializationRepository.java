package cn.org.openbanking.dcc.infra.persistence;

import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationDigest;
import cn.org.openbanking.dcc.domain.materialize.MaterializationStore;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.infra.persistence.entity.MaterializationEntity;
import cn.org.openbanking.dcc.infra.persistence.mapper.SnapshotCodec;
import cn.org.openbanking.dcc.infra.persistence.repo.MaterializationJpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JpaMaterializationRepository implements MaterializationStore {

    private final MaterializationJpaRepository rows;
    private final SnapshotCodec codec;
    private final TenantProvider tenants;

    public JpaMaterializationRepository(MaterializationJpaRepository rows, SnapshotCodec codec,
                                        TenantProvider tenants) {
        this.rows = rows;
        this.codec = codec;
        this.tenants = tenants;
    }

    @Override
    public boolean exists(Code applicationCode, TargetKind targetKind, String targetName) {
        return rows.existsByTenantIdAndApplicationCodeAndTargetKindAndTargetName(
                tenants.current().value(), applicationCode.value(), targetKind.name(), targetName);
    }

    @Override
    @Transactional
    public Materialization update(Materialization materialization) {
        return save(materialization);
    }

    @Override
    public Optional<Materialization> findByTarget(Code applicationCode, TargetKind targetKind, String targetName) {
        return rows.findByTenantIdAndApplicationCodeAndTargetKindAndTargetName(
                        tenants.current().value(), applicationCode.value(), targetKind.name(), targetName)
                .map(row -> codec.readMaterialization(row.getContent()));
    }

    @Override
    public Optional<Materialization> findById(UUID id) {
        return rows.findByIdAndTenantId(id, tenants.current().value())
                .map(row -> codec.readMaterialization(row.getContent()));
    }

    @Override
    public List<Materialization> findByApplication(Code applicationCode) {
        return rows.findAllByTenantIdAndApplicationCode(tenants.current().value(), applicationCode.value())
                .stream()
                .map(row -> codec.readMaterialization(row.getContent()))
                .toList();
    }

    @Override
    public List<Materialization> findAll() {
        return rows.findAllByTenantId(tenants.current().value()).stream()
                .map(row -> codec.readMaterialization(row.getContent()))
                .toList();
    }

    @Transactional
    public Materialization save(Materialization materialization) {
        UUID tenantId = tenants.current().value();
        String json = codec.writeMaterialization(materialization);
        String contentHash = MaterializationDigest.of(materialization);
        MaterializationEntity row = rows.findByIdAndTenantId(materialization.id(), tenantId).orElse(null);
        if (row == null) {
            row = new MaterializationEntity(materialization.id(), tenantId,
                    materialization.entityCode().value(), materialization.entityVersion().toString(),
                    materialization.applicationCode().value(), materialization.targetKind().name(),
                    materialization.targetName(), json, contentHash);
        } else {
            row.setEntityCode(materialization.entityCode().value());
            row.setEntityVersion(materialization.entityVersion().toString());
            row.setApplicationCode(materialization.applicationCode().value());
            row.setTargetKind(materialization.targetKind().name());
            row.setTargetName(materialization.targetName());
            row.setContent(json);
            row.setContentHash(contentHash);
        }
        // The @Version column makes a stale read-modify-write fail here instead of overwriting.
        rows.saveAndFlush(row);
        return materialization;
    }
}
