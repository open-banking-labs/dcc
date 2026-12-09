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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

    @Test
    void saveReplacesTheCarrierOfTheSameMaterialization() {
        UUID materializationId = UUID.randomUUID();
        String ref = "crm.replace_" + UUID.randomUUID().toString().substring(0, 8);
        Artifact first = Artifact.create(UUID.randomUUID(), tenants.current(), materializationId, TargetKind.TABLE,
                ref, "sha256:first", Instant.now());
        artifacts.save(first);
        Artifact second = Artifact.create(UUID.randomUUID(), tenants.current(), materializationId, TargetKind.TABLE,
                ref, "sha256:second", Instant.now().plusSeconds(1));

        artifacts.save(second);

        List<Artifact> rows = artifacts.findByApplication(new Code("crm")).stream()
                .filter(row -> row.materializationId().equals(materializationId))
                .toList();
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).contentHash()).isEqualTo("sha256:second");
    }

    @Test
    void databaseRejectsTwoCarriersForOneMaterialization() {
        UUID materializationId = UUID.randomUUID();
        String ref = "crm.unique_" + UUID.randomUUID().toString().substring(0, 8);
        artifacts.save(Artifact.create(UUID.randomUUID(), tenants.current(), materializationId, TargetKind.TABLE,
                ref, "sha256:first", Instant.now()));

        assertThatThrownBy(() -> jdbc.update("insert into artifact "
                        + "(id, tenant_id, materialization_id, kind, ref, content_hash, created_at) "
                        + "values (?, ?, ?, 'TABLE', ?, 'sha256:duplicate', ?)",
                UUID.randomUUID(), tenants.current().value(), materializationId, ref,
                Timestamp.from(Instant.now())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
