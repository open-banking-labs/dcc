package cn.org.openbanking.dcc.app.export;

import cn.org.openbanking.dcc.domain.export.ExportJob;
import cn.org.openbanking.dcc.domain.export.ExportJobStore;
import cn.org.openbanking.dcc.domain.export.ExportStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Startup recovery for the asynchronous export lifecycle. A process restart leaves RUNNING jobs without an
 * owner and PENDING jobs without a queued task; this service fails the former and re-submits the latter with
 * a bounded batch size.
 */
public final class ExportJobRecovery {

    private static final Logger log = LoggerFactory.getLogger(ExportJobRecovery.class);

    public static final String INTERRUPTED_MESSAGE = "interrupted by restart";
    public static final int DEFAULT_MAX_PENDING = 100;
    public static final Duration DEFAULT_RUNNING_TIMEOUT = Duration.ofMinutes(10);

    private final ExportJobStore jobs;
    private final ExportUseCase exports;
    private final Clock clock;
    private final int maxPending;
    private final Duration runningTimeout;

    public ExportJobRecovery(ExportJobStore jobs, ExportUseCase exports, Clock clock) {
        this(jobs, exports, clock, DEFAULT_MAX_PENDING, DEFAULT_RUNNING_TIMEOUT);
    }

    public ExportJobRecovery(ExportJobStore jobs, ExportUseCase exports, Clock clock, int maxPending,
                             Duration runningTimeout) {
        this.jobs = Objects.requireNonNull(jobs, "jobs");
        this.exports = Objects.requireNonNull(exports, "exports");
        this.clock = Objects.requireNonNull(clock, "clock");
        if (maxPending < 0) {
            throw new IllegalArgumentException("maxPending must not be negative");
        }
        if (runningTimeout == null || runningTimeout.isNegative()) {
            throw new IllegalArgumentException("runningTimeout must not be negative");
        }
        this.maxPending = maxPending;
        this.runningTimeout = runningTimeout;
    }

    public Report recover() {
        Instant startedBefore = clock.instant().minus(runningTimeout);
        int interrupted = 0;
        for (ExportJob job : jobs.findRunningStartedBefore(startedBefore)) {
            if (jobs.failForRecovery(job.id(), ExportStatus.RUNNING, INTERRUPTED_MESSAGE)) {
                interrupted++;
            } else {
                log.info("Export job {} changed state during recovery; not marked interrupted", job.id());
            }
        }

        int resubmitted = 0;
        int rejected = 0;
        List<ExportJob> pending = jobs.findPendingForRecovery(maxPending);
        for (ExportJob job : pending) {
            try {
                exports.resume(job);
                resubmitted++;
            } catch (RuntimeException rejectedSubmission) {
                log.warn("Export recovery could not resubmit job {}: {}", job.id(),
                        message(rejectedSubmission));
                if (jobs.failForRecovery(job.id(), ExportStatus.PENDING, ExportUseCase.QUEUE_FULL_MESSAGE)) {
                    rejected++;
                }
            }
        }

        log.info("Export recovery finished: interrupted={}, resubmitted={}, rejected={}",
                interrupted, resubmitted, rejected);
        return new Report(interrupted, resubmitted, rejected);
    }

    /** Counts from one recovery pass; exposed for startup logging and tests. */
    public record Report(int interrupted, int resubmitted, int rejected) {
    }

    private static String message(RuntimeException error) {
        String message = error.getMessage();
        return message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
    }
}
