package cn.org.openbanking.dcc.domain.export;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port for export jobs. Request-scoped reads and transitions are bound to the current tenant;
 * the {@code *ForRecovery} operations run at startup, before a tenant context exists, and span all tenants.
 */
public interface ExportJobStore {

    /**
     * Persists a newly created job. Lifecycle transitions must use the conditional methods below so a
     * concurrent or restarted writer cannot move a terminal job backwards.
     */
    ExportJob save(ExportJob job);

    Optional<ExportJob> findById(UUID id);

    List<ExportJob> findAll();

    /**
     * Moves a pending job to running.
     *
     * @return {@code true} only when the stored row was PENDING; a terminal or already-running job is never
     *         overwritten.
     */
    boolean start(UUID id);

    /**
     * Completes a running job.
     *
     * @return {@code true} only when the stored row was RUNNING; a terminal job is never overwritten.
     */
    boolean succeed(UUID id, String fileName);

    /**
     * Fails a running job.
     *
     * @return {@code true} only when the stored row was RUNNING; a terminal job is never overwritten.
     */
    boolean fail(UUID id, String message);

    /**
     * Fails a job whose submission to the executor was rejected before it could start.
     *
     * @return {@code true} only when the stored row was still PENDING.
     */
    boolean failPending(UUID id, String message);

    /**
     * Startup recovery: lists PENDING jobs for every tenant, oldest first. Recovery runs before any request
     * exists, so it cannot use the tenant-scoped reads above.
     */
    List<ExportJob> findPendingForRecovery(int limit);

    /** Startup recovery: lists RUNNING jobs whose start time is older than {@code startedBefore}. */
    List<ExportJob> findRunningStartedBefore(Instant startedBefore);

    /**
     * Startup recovery: applies a terminal FAILED transition for a job of any tenant, guarded by the expected
     * current status so a concurrently changed job is left untouched.
     */
    boolean failForRecovery(UUID id, ExportStatus expected, String message);
}
