package cn.org.openbanking.dcc.infra.persistence.repo;

import cn.org.openbanking.dcc.infra.persistence.entity.ReferenceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ReferenceJpaRepository extends JpaRepository<ReferenceEntity, UUID> {

    List<ReferenceEntity> findByTenantIdAndToKindAndToCode(UUID tenantId, String toKind, String toCode);

    List<ReferenceEntity> findByTenantIdAndToCode(UUID tenantId, String toCode);

    int countByTenantIdAndFromKindAndToCode(UUID tenantId, String fromKind, String toCode);

    void deleteByTenantIdAndFromKindAndFromCode(UUID tenantId, String fromKind, String fromCode);
}
