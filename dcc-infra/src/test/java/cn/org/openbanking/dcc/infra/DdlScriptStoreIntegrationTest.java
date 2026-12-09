package cn.org.openbanking.dcc.infra;

import cn.org.openbanking.dcc.domain.ddl.DdlScript;
import cn.org.openbanking.dcc.infra.PersistenceTestApplication.FixedTenantProvider;
import cn.org.openbanking.dcc.infra.persistence.JdbcDdlScriptStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** V8 ddl_script persistence: tenant isolation and idempotent version transitions. */
@SpringBootTest
class DdlScriptStoreIntegrationTest {

    @Autowired
    private JdbcDdlScriptStore store;

    @Autowired
    private FixedTenantProvider tenants;

    @BeforeEach
    void resetTenant() {
        tenants.set(FixedTenantProvider.TENANT_A);
    }

    @Test
    void storesScriptsByTargetAndIgnoresRepeatedChanges() {
        DdlScript first = script("V001", null, "1.1.0", "CREATE TABLE crm.customer ();", false);
        DdlScript second = script("V002", "1.1.0", "1.2.0",
                "ALTER TABLE crm.customer ADD COLUMN nickname varchar(64);", false);
        DdlScript reviewed = script("V003", "1.2.0", "1.3.0", "-- requires-review: shrink_plan", true);

        store.save(first);
        store.save(first);
        store.save(second);
        store.save(reviewed);
        store.save(script("V004", "1.1.0", "1.2.0", "different script text", false));

        assertThat(store.findByTarget("crm", "crm.customer"))
                .extracting(DdlScript::scriptVersion).containsExactly("V001", "V002", "V003");
        assertThat(store.findAll()).hasSize(3);
        assertThat(store.findByTarget("crm", "crm.customer").get(0).checksum()).isEqualTo(first.checksum());
        assertThat(store.findByTarget("crm", "crm.customer"))
                .extracting(DdlScript::requiresReview).containsExactly(false, false, true);

        tenants.set(FixedTenantProvider.TENANT_B);
        assertThat(store.findAll()).isEmpty();
    }

    private DdlScript script(String version, String from, String to, String sql, boolean requiresReview) {
        return DdlScript.create(UUID.randomUUID(), tenants.current(), "crm", "crm.customer", "customer",
                from, to, version, "test script", "POSTGRESQL", sql, requiresReview,
                Instant.parse("2026-12-09T10:00:00Z"));
    }
}
