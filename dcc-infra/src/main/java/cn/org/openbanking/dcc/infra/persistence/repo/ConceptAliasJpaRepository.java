package cn.org.openbanking.dcc.infra.persistence.repo;

import cn.org.openbanking.dcc.infra.persistence.entity.ConceptAliasEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConceptAliasJpaRepository extends JpaRepository<ConceptAliasEntity, ConceptAliasEntity.Key> {

    Optional<ConceptAliasEntity> findByTenantIdAndAlias(UUID tenantId, String alias);

    List<ConceptAliasEntity> findByTenantIdAndConceptId(UUID tenantId, UUID conceptId);

    void deleteByTenantIdAndConceptId(UUID tenantId, UUID conceptId);
}
