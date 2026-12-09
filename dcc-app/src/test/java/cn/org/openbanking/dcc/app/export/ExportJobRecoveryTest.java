package cn.org.openbanking.dcc.app.export;

import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportJob;
import cn.org.openbanking.dcc.domain.export.ExportJobStore;
import cn.org.openbanking.dcc.domain.export.ExportScope;
import cn.org.openbanking.dcc.domain.export.ExportStatus;
import cn.org.openbanking.dcc.domain.export.ExportType;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Restart recovery: stale RUNNING jobs are failed and PENDING jobs are re-submitted with a bound. */
class ExportJobRecoveryTest {

    private static final Instant NOW = Instant.parse("2026-12-09T12:00:00Z");
    private static final TenantId TENANT = TenantId.of("11111111-1111-4111-8111-111111111111");

    private final ExportJobStore jobs = mock(ExportJobStore.class);
    private final ExportUseCase exports = mock(ExportUseCase.class);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void marksStaleRunningJobsFailedAndResubmitsPendingJobs() {
        ExportJob stale = job(ExportStatus.RUNNING, NOW.minus(Duration.ofMinutes(30)));
        ExportJob pending = job(ExportStatus.PENDING, NOW);
        when(jobs.findRunningStartedBefore(NOW.minus(Duration.ofMinutes(10)))).thenReturn(List.of(stale));
        when(jobs.findPendingForRecovery(5)).thenReturn(List.of(pending));
        when(jobs.failForRecovery(stale.id(), ExportStatus.RUNNING, "interrupted by restart")).thenReturn(true);

        ExportJobRecovery.Report report = recovery(5).recover();

        assertThat(report.interrupted()).isEqualTo(1);
        assertThat(report.resubmitted()).isEqualTo(1);
        assertThat(report.rejected()).isZero();
        verify(jobs).failForRecovery(stale.id(), ExportStatus.RUNNING, "interrupted by restart");
        verify(exports).resume(pending);
    }

    @Test
    void pendingJobRejectedByTheExecutorIsMarkedFailed() {
        ExportJob pending = job(ExportStatus.PENDING, NOW);
        when(jobs.findRunningStartedBefore(NOW.minus(Duration.ofMinutes(10)))).thenReturn(List.of());
        when(jobs.findPendingForRecovery(5)).thenReturn(List.of(pending));
        doThrow(new RejectedExecutionException("queue is full")).when(exports).resume(pending);
        when(jobs.failForRecovery(pending.id(), ExportStatus.PENDING, ExportUseCase.QUEUE_FULL_MESSAGE))
                .thenReturn(true);

        ExportJobRecovery.Report report = recovery(5).recover();

        assertThat(report.resubmitted()).isZero();
        assertThat(report.rejected()).isEqualTo(1);
        verify(jobs).failForRecovery(pending.id(), ExportStatus.PENDING, "export queue is full");
    }

    @Test
    void onlyJobsStartedBeforeTheTimeoutAreInterrupted() {
        ExportJob recent = job(ExportStatus.RUNNING, NOW.minus(Duration.ofMinutes(1)));
        when(jobs.findRunningStartedBefore(NOW.minus(Duration.ofMinutes(10)))).thenReturn(List.of());
        when(jobs.findPendingForRecovery(5)).thenReturn(List.of());

        ExportJobRecovery.Report report = recovery(5).recover();

        assertThat(report.interrupted()).isZero();
        assertThat(recent.status()).isEqualTo(ExportStatus.RUNNING);
        verify(jobs, org.mockito.Mockito.never())
                .failForRecovery(recent.id(), ExportStatus.RUNNING, "interrupted by restart");
    }

    private ExportJobRecovery recovery(int maxPending) {
        return new ExportJobRecovery(jobs, exports, clock, maxPending, Duration.ofMinutes(10));
    }

    private static ExportJob job(ExportStatus status, Instant createdAt) {
        ExportJob pending = ExportJob.create(UUID.randomUUID(), TENANT, ExportType.API_DOC,
                ExportFormat.MARKDOWN, ExportScope.tenant(), createdAt);
        return ExportJob.restore(pending.id(), pending.tenant(), pending.type(), pending.format(), pending.scope(),
                pending.dialectCode(), pending.baseline(), status, null, null, pending.createdAt());
    }
}
