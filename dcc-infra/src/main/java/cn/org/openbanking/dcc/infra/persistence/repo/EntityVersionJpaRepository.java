package cn.org.openbanking.dcc.infra.persistence.repo;

import cn.org.openbanking.dcc.infra.persistence.entity.LogicalEntityVersionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EntityVersionJpaRepository extends JpaRepository<LogicalEntityVersionEntity, UUID> {

    Optional<LogicalEntityVersionEntity> findByEntityIdAndVersion(UUID entityId, String version);

    List<LogicalEntityVersionEntity> findByEntityId(UUID entityId);

    boolean existsByEntityIdAndContentHash(UUID entityId, String contentHash);

    Optional<LogicalEntityVersionEntity> findByEntityIdAndContentHash(UUID entityId, String contentHash);
}
