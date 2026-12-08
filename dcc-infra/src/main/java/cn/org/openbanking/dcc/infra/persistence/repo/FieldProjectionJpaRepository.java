package cn.org.openbanking.dcc.infra.persistence.repo;

import cn.org.openbanking.dcc.infra.persistence.entity.EntityFieldProjectionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface FieldProjectionJpaRepository extends JpaRepository<EntityFieldProjectionEntity, EntityFieldProjectionEntity.Key> {

    void deleteByEntityIdAndVersion(UUID entityId, String version);
}
