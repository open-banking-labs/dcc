package cn.org.openbanking.dcc.infra;

import cn.org.openbanking.dcc.domain.export.ExportJob;
import cn.org.openbanking.dcc.domain.export.ExportScope;
import cn.org.openbanking.dcc.domain.export.ExportStatus;
import cn.org.openbanking.dcc.domain.export.ExportType;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.infra.PersistenceTestApplication.FixedTenantProvider;
import cn.org.openbanking.dcc.infra.persistence.JdbcExportJobStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** V5 export_job persistence with the real Flyway schema and per-tenant reads. */
@SpringBootTest
class ExportJobStoreIntegrationTest {

    @Autowired
    private JdbcExportJobStore jobs;

    @Autowired
    private FixedTenantProvider tenants;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetTenant() {
        tenants.set(FixedTenantProvider.TENANT_A);
    }

    @Test
    void savesStatusTransitionsAndScopesJobsByTenant() {
        ExportScope scope = ExportScope.of("crm", List.of("POST /customers"));
        ExportJob pending = ExportJob.create(UUID.randomUUID(), tenants.current(), ExportType.API_DOC,
                ExportFormat.MARKDOWN, scope, Instant.parse("2026-12-09T10:00:00Z"));
        jobs.save(pending);
        jobs.save(pending.start());
        ExportJob done = pending.start().succeed("job-api.md");
        jobs.save(done);

        assertThat(jobs.findById(pending.id())).contains(done);
        assertThat(jobs.findAll()).extracting(ExportJob::id).contains(pending.id());

        tenants.set(FixedTenantProvider.TENANT_B);
        assertThat(jobs.findById(pending.id())).isEmpty();
        assertThat(jobs.findAll()).extracting(ExportJob::id).doesNotContain(pending.id());

        ExportJob other = ExportJob.create(UUID.randomUUID(), tenants.current(), ExportType.DDL,
                ExportFormat.SQL, ExportScope.tenant(), Instant.now());
        jobs.save(other.start().fail("boom"));
        assertThat(jobs.findById(other.id())).get()
                .extracting(ExportJob::status, ExportJob::error)
                .containsExactly(ExportStatus.FAILED, "boom");

        tenants.set(FixedTenantProvider.TENANT_A);
        assertThat(jobs.findById(pending.id())).get()
                .extracting(ExportJob::status, ExportJob::fileName)
                .containsExactly(ExportStatus.SUCCEEDED, "job-api.md");
        assertThat(jobs.findAll()).extracting(ExportJob::id).doesNotContain(other.id());
    }

    @Test
    void dialectCodeIsPersistedAndReadBack() {
        ExportJob job = ExportJob.create(UUID.randomUUID(), tenants.current(), ExportType.DDL,
                ExportFormat.SQL, ExportScope.tenant(), "MYSQL", Instant.now());
        jobs.save(job);

        assertThat(jobs.findById(job.id()).orElseThrow().dialectCode()).isEqualTo("MYSQL");
        assertThat(jobs.findById(job.id()).orElseThrow().start().dialectCode()).isEqualTo("MYSQL");
    }

    @Test
    void baselineIsPersistedAndReadBack() {
        ExportJob job = ExportJob.create(UUID.randomUUID(), tenants.current(), ExportType.DDL,
                ExportFormat.SQL, ExportScope.tenant(), "MYSQL", true, Instant.now());
        jobs.save(job);

        ExportJob reloaded = jobs.findById(job.id()).orElseThrow();
        assertThat(reloaded.baseline()).isTrue();
        assertThat(reloaded.start().baseline()).isTrue();
        assertThat(ExportJob.create(UUID.randomUUID(), tenants.current(), ExportType.DDL, ExportFormat.SQL,
                ExportScope.tenant(), Instant.now()).baseline()).isFalse();
    }

    @Test
    void conditionalTransitionsNeverOverwriteATerminalState() {
        ExportJob job = ExportJob.create(UUID.randomUUID(), tenants.current(), ExportType.API_DOC,
                ExportFormat.MARKDOWN, ExportScope.tenant(), Instant.now());
        jobs.save(job);
        UUID id = job.id();

        assertThat(jobs.fail(id, "too early")).isFalse();
        assertThat(jobs.succeed(id, "too-early.md")).isFalse();
        assertThat(jobs.start(id)).isTrue();
        assertThat(jobs.start(id)).isFalse();

        assertThat(jobs.succeed(id, "job.md")).isTrue();
        assertThat(jobs.succeed(id, "late.md")).isFalse();
        assertThat(jobs.fail(id, "late failure")).isFalse();

        assertThat(jobs.findById(id)).get()
                .extracting(ExportJob::status, ExportJob::fileName, ExportJob::error)
                .containsExactly(ExportStatus.SUCCEEDED, "job.md", null);
    }

    @Test
    void lateSuccessCannotReplaceAFailedJob() {
        ExportJob job = ExportJob.create(UUID.randomUUID(), tenants.current(), ExportType.DDL,
                ExportFormat.SQL, ExportScope.tenant(), Instant.now());
        jobs.save(job);
        assertThat(jobs.start(job.id())).isTrue();
        assertThat(jobs.fail(job.id(), "render exploded")).isTrue();

        assertThat(jobs.succeed(job.id(), "late.md")).isFalse();
        assertThat(jobs.start(job.id())).isFalse();

        assertThat(jobs.findById(job.id())).get()
                .extracting(ExportJob::status, ExportJob::fileName, ExportJob::error)
                .containsExactly(ExportStatus.FAILED, null, "render exploded");
    }

    @Test
    void failPendingMarksARejectedSubmissionWithoutTouchingATerminalJob() {
        ExportJob job = ExportJob.create(UUID.randomUUID(), tenants.current(), ExportType.DICTIONARY,
                ExportFormat.XLSX, ExportScope.tenant(), Instant.now());
        jobs.save(job);

        assertThat(jobs.failPending(job.id(), "export queue is full")).isTrue();
        assertThat(jobs.failPending(job.id(), "again")).isFalse();
        assertThat(jobs.findById(job.id())).get()
                .extracting(ExportJob::status, ExportJob::error)
                .containsExactly(ExportStatus.FAILED, "export queue is full");
    }

    @Test
    void recoveryQueriesFindStaleRunningAndPendingAcrossTenants() {
        Instant now = Instant.now();
        ExportJob stale = ExportJob.create(UUID.randomUUID(), FixedTenantProvider.TENANT_A,
                ExportType.API_DOC, ExportFormat.MARKDOWN, ExportScope.tenant(), now.minus(Duration.ofMinutes(20)));
        jobs.save(stale);
        assertThat(jobs.start(stale.id())).isTrue();
        jdbc.update("update export_job set started_at = ? where id = ?",
                Timestamp.from(now.minus(Duration.ofMinutes(20))), stale.id());

        ExportJob recent = ExportJob.create(UUID.randomUUID(), FixedTenantProvider.TENANT_A,
                ExportType.API_DOC, ExportFormat.MARKDOWN, ExportScope.tenant(), now);
        jobs.save(recent);
        assertThat(jobs.start(recent.id())).isTrue();

        tenants.set(FixedTenantProvider.TENANT_B);
        ExportJob pendingOtherTenant = ExportJob.create(UUID.randomUUID(), tenants.current(), ExportType.API_DOC,
                ExportFormat.MARKDOWN, ExportScope.tenant(), now.minus(Duration.ofMinutes(1)));
        jobs.save(pendingOtherTenant);
        tenants.set(FixedTenantProvider.TENANT_A);

        assertThat(jobs.findRunningStartedBefore(now.minus(Duration.ofMinutes(10))))
                .extracting(ExportJob::id).contains(stale.id()).doesNotContain(recent.id());
        assertThat(jobs.findPendingForRecovery(100)).extracting(ExportJob::id)
                .contains(pendingOtherTenant.id());
        assertThat(jobs.failForRecovery(stale.id(), ExportStatus.RUNNING, "interrupted by restart")).isTrue();
        assertThat(jobs.failForRecovery(stale.id(), ExportStatus.RUNNING, "again")).isFalse();

        assertThat(jobs.findById(stale.id())).get()
                .extracting(ExportJob::status, ExportJob::error)
                .containsExactly(ExportStatus.FAILED, "interrupted by restart");
        tenants.set(FixedTenantProvider.TENANT_B);
        assertThat(jobs.findById(pendingOtherTenant.id())).get()
                .extracting(ExportJob::status).isEqualTo(ExportStatus.PENDING);
    }

    @Test
    void allScopeRoundTripsWithoutApplicationOrCodes() {
        ExportJob job = ExportJob.create(UUID.randomUUID(), TenantId.of(FixedTenantProvider.TENANT_A.toString()),
                ExportType.DICTIONARY, ExportFormat.XLSX, ExportScope.tenant(), Instant.now());
        jobs.save(job);

        ExportJob reloaded = jobs.findById(job.id()).orElseThrow();
        assertThat(reloaded.scope().all()).isTrue();
        assertThat(reloaded.scope().applicationCode()).isNull();
        assertThat(reloaded.scope().codes()).isEmpty();
    }
}
