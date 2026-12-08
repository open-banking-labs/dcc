package cn.org.openbanking.dcc.infra.persistence.repo;

import cn.org.openbanking.dcc.infra.persistence.entity.ConceptEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConceptJpaRepository extends JpaRepository<ConceptEntity, UUID> {

    Optional<ConceptEntity> findByTenantIdAndCode(UUID tenantId, String code);

    Optional<ConceptEntity> findByIdAndTenantId(UUID id, UUID tenantId);

    List<ConceptEntity> findAllByTenantId(UUID tenantId);
}
