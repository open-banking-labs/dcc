package cn.org.openbanking.dcc.infra.persistence.repo;

import cn.org.openbanking.dcc.infra.persistence.entity.LogicalEntityRow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LogicalEntityJpaRepository extends JpaRepository<LogicalEntityRow, UUID> {

    Optional<LogicalEntityRow> findByTenantIdAndCode(UUID tenantId, String code);

    List<LogicalEntityRow> findAllByTenantId(UUID tenantId);
}
