package cn.org.openbanking.dcc.infra.persistence;

import cn.org.openbanking.dcc.domain.platform.EntityQuota;
import cn.org.openbanking.dcc.domain.platform.QuotaExceededException;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.UUID;

/** Enforces the current tenant's plan limit on logical entity creation. */
@Repository
public class JdbcQuotaGuard implements EntityQuota {

    private static final String DEFAULT_PLAN = "free";

    private final JdbcTemplate jdbc;
    private final TenantProvider tenants;

    public JdbcQuotaGuard(JdbcTemplate jdbc, TenantProvider tenants) {
        this.jdbc = jdbc;
        this.tenants = tenants;
    }

    @Override
    public void assertCanCreateEntity() {
        UUID tenantId = tenants.current().value();
        // Serialize quota checks for a tenant before counting: two creators must not both see a free slot.
        jdbc.query("select id from tenant where id = ? for update", rs -> { }, tenantId);
        String planCode = jdbc.query("select plan_code from tenant where id = ?",
                        (rs, rowNum) -> {
                            String code = rs.getString("plan_code");
                            return code == null || code.isBlank() ? DEFAULT_PLAN : code;
                        }, tenantId).stream().findFirst().orElse(DEFAULT_PLAN);
        Integer maxEntities = jdbc.query("select max_entities from plan where code = ?",
                (rs, rowNum) -> rs.getInt("max_entities"), planCode).stream().findFirst().orElse(null);
        if (maxEntities == null) {
            throw new ValidationFailedException("Unknown plan: " + planCode, "planCode");
        }
        Integer used = jdbc.queryForObject("select count(*) from logical_entity where tenant_id = ?",
                Integer.class, tenantId);
        int entityCount = used == null ? 0 : used;
        if (entityCount >= maxEntities) {
            throw new QuotaExceededException("Entity quota exceeded for plan " + planCode
                    + ": " + entityCount + "/" + maxEntities);
        }
    }
}
