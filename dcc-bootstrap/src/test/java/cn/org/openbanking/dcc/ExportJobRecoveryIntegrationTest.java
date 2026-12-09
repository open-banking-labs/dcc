package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.app.export.ExportJobRecovery;
import cn.org.openbanking.dcc.app.export.ExportUseCase;
import cn.org.openbanking.dcc.domain.export.ExportJob;
import cn.org.openbanking.dcc.domain.export.ExportStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Restart recovery against the real Flyway schema: stale RUNNING fails, PENDING resumes to SUCCEEDED. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test")
class ExportJobRecoveryIntegrationTest {

    private static final UUID TENANT = UUID.fromString(DccApplication.DEFAULT_TENANT_ID);

    @Autowired
    private ExportJobRecovery recovery;

    @Autowired
    private ExportUseCase exports;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void staleRunningBecomesFailedAndPendingRunsToSucceeded() throws Exception {
        Instant now = Instant.now();
        UUID interrupted = insertJob("RUNNING", now.minus(Duration.ofMinutes(30)),
                now.minus(Duration.ofMinutes(30)));
        UUID pending = insertJob("PENDING", now, null);

        ExportJobRecovery.Report report = recovery.recover();

        assertThat(report.interrupted()).isGreaterThanOrEqualTo(1);
        assertThat(report.resubmitted()).isGreaterThanOrEqualTo(1);
        assertThat(status(interrupted)).isEqualTo("FAILED");
        assertThat(error(interrupted)).isEqualTo("interrupted by restart");
        assertThat(awaitTerminal(pending)).isEqualTo(ExportStatus.SUCCEEDED);
        assertThat(exports.get(pending).fileName()).endsWith(".md");
    }

    @Test
    void aRunningJobInsideTheTimeoutIsLeftAlone() {
        UUID running = insertJob("RUNNING", Instant.now(), Instant.now().minus(Duration.ofMinutes(1)));

        recovery.recover();

        assertThat(status(running)).isEqualTo("RUNNING");
    }

    private UUID insertJob(String status, Instant createdAt, Instant startedAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into export_job (id, tenant_id, type, format, all_scope, status, created_at, "
                        + "started_at, dialect_code, baseline) values (?, ?, 'API_DOC', 'MARKDOWN', true, ?, ?, ?, "
                        + "'POSTGRESQL', false)",
                id, TENANT, status, Timestamp.from(createdAt),
                startedAt == null ? null : Timestamp.from(startedAt));
        return id;
    }

    private String status(UUID id) {
        return jdbc.queryForObject("select status from export_job where id = ?", String.class, id);
    }

    private String error(UUID id) {
        return jdbc.queryForObject("select error from export_job where id = ?", String.class, id);
    }

    private ExportStatus awaitTerminal(UUID id) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        ExportStatus status = exports.get(id).status();
        while (status != ExportStatus.SUCCEEDED && status != ExportStatus.FAILED
                && System.nanoTime() < deadline) {
            Thread.sleep(10);
            status = exports.get(id).status();
        }
        return status;
    }
}
