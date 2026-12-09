package cn.org.openbanking.dcc.infra.persistence;

import cn.org.openbanking.dcc.domain.governance.AuditLog;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public class JdbcAuditLog implements AuditLog {

    private final JdbcTemplate jdbc;
    private final TenantProvider tenants;

    public JdbcAuditLog(JdbcTemplate jdbc, TenantProvider tenants) {
        this.jdbc = jdbc;
        this.tenants = tenants;
    }

    @Override
    public void record(String actor, String action, String targetType, String targetCode, String detail) {
        jdbc.update("insert into audit_entry (id, tenant_id, actor, action, target_type, target_code, detail) "
                        + "values (?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), tenants.current().value(), actor, action, targetType, targetCode, detail);
    }
}
