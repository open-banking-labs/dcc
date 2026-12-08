package cn.org.openbanking.dcc.infra.persistence.repo;

import cn.org.openbanking.dcc.infra.persistence.entity.DictionaryItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DictionaryJpaRepository extends JpaRepository<DictionaryItemEntity, UUID> {

    Optional<DictionaryItemEntity> findByTenantIdAndCode(UUID tenantId, String code);

    Optional<DictionaryItemEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    List<DictionaryItemEntity> findAllByTenantId(UUID tenantId);
}
