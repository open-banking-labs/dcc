package cn.org.openbanking.dcc.infra.persistence.repo;

import cn.org.openbanking.dcc.infra.persistence.entity.MaterializationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MaterializationJpaRepository extends JpaRepository<MaterializationEntity, UUID> {

    boolean existsByTenantIdAndApplicationCodeAndTargetKindAndTargetName(
            UUID tenantId, String applicationCode, String targetKind, String targetName);

    Optional<MaterializationEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<MaterializationEntity> findByTenantIdAndApplicationCodeAndTargetKindAndTargetName(
            UUID tenantId, String applicationCode, String targetKind, String targetName);

    List<MaterializationEntity> findAllByTenantId(UUID tenantId);

    List<MaterializationEntity> findAllByTenantIdAndApplicationCode(UUID tenantId, String applicationCode);
}
