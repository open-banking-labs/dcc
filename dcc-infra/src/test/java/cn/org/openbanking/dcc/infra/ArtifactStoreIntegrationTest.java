package cn.org.openbanking.dcc.infra;

import cn.org.openbanking.dcc.domain.artifact.Artifact;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.infra.PersistenceTestApplication.FixedTenantProvider;
import cn.org.openbanking.dcc.infra.persistence.JdbcArtifactStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** L4 carrier persistence against H2 in PostgreSQL mode with the real V4 flyway schema. */
@SpringBootTest
class ArtifactStoreIntegrationTest {

    @Autowired
    private JdbcArtifactStore artifacts;

    @Autowired
    private FixedTenantProvider tenants;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetTenant() {
        tenants.set(FixedTenantProvider.TENANT_A);
    }

    @Test
    void saveFindAndDeleteAreTenantScoped() {
        UUID materializationId = UUID.randomUUID();
        String ref = "crm.artifact_" + UUID.randomUUID().toString().substring(0, 8);
        Artifact row = Artifact.create(UUID.randomUUID(), tenants.current(), materializationId, TargetKind.API,
                ref, "sha256:artifact-it", Instant.now());
        artifacts.save(row);

        assertThat(artifacts.findByApplication(new Code("crm")))
                .extracting(Artifact::id).contains(row.id());
        assertThat(artifacts.findByApplication(new Code("absent")))
                .extracting(Artifact::id).doesNotContain(row.id());

        tenants.set(FixedTenantProvider.TENANT_B);
        assertThat(artifacts.findByApplication(new Code("crm")))
                .extracting(Artifact::id).doesNotContain(row.id());
        artifacts.deleteByMaterialization(materializationId);

        tenants.set(FixedTenantProvider.TENANT_A);
        assertThat(artifacts.findByApplication(new Code("crm")))
                .extracting(Artifact::id).contains(row.id());
        artifacts.deleteByMaterialization(materializationId);
        assertThat(artifacts.findByApplication(new Code("crm")))
                .extracting(Artifact::id).doesNotContain(row.id());
        Integer remaining = jdbc.queryForObject("select count(*) from artifact where id = ?", Integer.class, row.id());
        assertThat(remaining).isZero();
    }
}
