package cn.org.openbanking.dcc.infra;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.infra.PersistenceTestApplication.FixedTenantProvider;
import cn.org.openbanking.dcc.infra.persistence.JdbcQuotaGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** S-02 against the real Flyway schema: quota uses the current tenant's plan. */
@SpringBootTest
@Transactional
class EntityQuotaIntegrationTest {

    @Autowired
    private JdbcQuotaGuard guard;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private FixedTenantProvider tenants;

    @AfterEach
    void resetTenant() {
        tenants.set(FixedTenantProvider.TENANT_A);
    }

    @Test
    void planLimitBlocksCreationForCurrentTenantOnly() {
        UUID tenantId = UUID.randomUUID();
        tenants.set(new TenantId(tenantId));
        jdbc.update("insert into tenant (id, code, name, status, plan_code) values (?, ?, ?, 'ACTIVE', 'tiny')",
                tenantId, "quota." + tenantId, "Quota tenant");
        jdbc.update("insert into plan (code, name, max_entities, max_calls_per_month, monthly_price_cents) "
                + "values ('tiny', 'Tiny', 1, 10, 0)");
        jdbc.update("insert into logical_entity (id, tenant_id, code, concept_code, name, status, current_version) "
                        + "values (?, ?, ?, 'customer', 'entity', 'DRAFT', '1.0.0')",
                UUID.randomUUID(), tenantId, "quota.entity." + tenantId);

        assertThatThrownBy(guard::assertCanCreateEntity)
                .isInstanceOf(DomainException.class)
                .extracting(error -> ((DomainException) error).errorCode())
                .isEqualTo(ErrorCode.QUOTA_EXCEEDED);

        tenants.set(FixedTenantProvider.TENANT_B);
        assertThatCode(guard::assertCanCreateEntity).doesNotThrowAnyException();
    }

    @Test
    void nullPlanCodeUsesFreePlan() {
        UUID tenantId = UUID.randomUUID();
        tenants.set(new TenantId(tenantId));
        jdbc.update("insert into tenant (id, code, name, status) values (?, ?, ?, 'ACTIVE')",
                tenantId, "free." + tenantId, "Default plan tenant");

        assertThatCode(guard::assertCanCreateEntity).doesNotThrowAnyException();
    }
}
