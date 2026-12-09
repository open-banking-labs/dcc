package cn.org.openbanking.dcc.infra.persistence;

import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportJob;
import cn.org.openbanking.dcc.domain.export.ExportJobStore;
import cn.org.openbanking.dcc.domain.export.ExportScope;
import cn.org.openbanking.dcc.domain.export.ExportStatus;
import cn.org.openbanking.dcc.domain.export.ExportType;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * JDBC export job store. Request-scoped reads and lifecycle transitions are bound to the current tenant;
 * the {@code *ForRecovery} operations run before any request and deliberately span every tenant.
 */
@Repository
public class JdbcExportJobStore implements ExportJobStore {

    private static final String COLUMNS =
            "id, tenant_id, type, format, application_code, codes, all_scope, dialect_code, baseline, "
                    + "status, file_name, error, created_at";

    private final JdbcTemplate jdbc;
    private final TenantProvider tenants;

    public JdbcExportJobStore(JdbcTemplate jdbc, TenantProvider tenants) {
        this.jdbc = jdbc;
        this.tenants = tenants;
    }

    @Override
    public ExportJob save(ExportJob job) {
        TenantId tenant = tenants.current();
        if (!job.tenant().equals(tenant)) {
            throw new ValidationFailedException("Export job tenant does not match current tenant", "tenant");
        }
        List<Object> values = values(job, tenant);
        int updated = jdbc.update("update export_job set type = ?, format = ?, application_code = ?, codes = ?, "
                        + "all_scope = ?, dialect_code = ?, baseline = ?, status = ?, file_name = ?, error = ? "
                        + "where id = ? and tenant_id = ?",
                values.get(2), values.get(3), values.get(4), values.get(5), values.get(6), values.get(7),
                values.get(8), values.get(9), values.get(10), values.get(11), job.id(), tenant.value());
        if (updated == 0) {
            jdbc.update("insert into export_job (" + COLUMNS + ") values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    values.toArray());
        }
        return job;
    }

    @Override
    public Optional<ExportJob> findById(UUID id) {
        return jdbc.query("select " + COLUMNS + " from export_job where id = ? and tenant_id = ?",
                this::map, id, tenants.current().value()).stream().findFirst();
    }

    @Override
    public List<ExportJob> findAll() {
        return jdbc.query("select " + COLUMNS + " from export_job where tenant_id = ? "
                + "order by created_at desc, id", this::map, tenants.current().value());
    }

    /** Conditional PENDING -> RUNNING; a terminal or already-running row is left untouched. */
    @Override
    public boolean start(UUID id) {
        return jdbc.update("update export_job set status = ?, started_at = current_timestamp "
                        + "where id = ? and tenant_id = ? and status = ?",
                ExportStatus.RUNNING.name(), id, tenants.current().value(),
                ExportStatus.PENDING.name()) == 1;
    }

    /** Conditional RUNNING -> SUCCEEDED; a FAILED or already-succeeded row is left untouched. */
    @Override
    public boolean succeed(UUID id, String fileName) {
        requireFileName(fileName);
        return jdbc.update("update export_job set status = ?, file_name = ?, error = null "
                        + "where id = ? and tenant_id = ? and status = ?",
                ExportStatus.SUCCEEDED.name(), fileName, id, tenants.current().value(),
                ExportStatus.RUNNING.name()) == 1;
    }

    /** Conditional RUNNING -> FAILED; a terminal row is left untouched. */
    @Override
    public boolean fail(UUID id, String message) {
        return jdbc.update("update export_job set status = ?, file_name = null, error = ? "
                        + "where id = ? and tenant_id = ? and status = ?",
                ExportStatus.FAILED.name(), error(message), id, tenants.current().value(),
                ExportStatus.RUNNING.name()) == 1;
    }

    /** Conditional PENDING -> FAILED for a submission the executor rejected. */
    @Override
    public boolean failPending(UUID id, String message) {
        return jdbc.update("update export_job set status = ?, file_name = null, error = ? "
                        + "where id = ? and tenant_id = ? and status = ?",
                ExportStatus.FAILED.name(), error(message), id, tenants.current().value(),
                ExportStatus.PENDING.name()) == 1;
    }

    @Override
    public List<ExportJob> findPendingForRecovery(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return jdbc.query("select " + COLUMNS + " from export_job where status = ? "
                + "order by created_at, id limit ?", this::map, ExportStatus.PENDING.name(), limit);
    }

    @Override
    public List<ExportJob> findRunningStartedBefore(Instant startedBefore) {
        return jdbc.query("select " + COLUMNS + " from export_job where status = ? "
                        + "and coalesce(started_at, created_at) < ? order by created_at, id",
                this::map, ExportStatus.RUNNING.name(), Timestamp.from(startedBefore));
    }

    @Override
    public boolean failForRecovery(UUID id, ExportStatus expected, String message) {
        if (expected != ExportStatus.PENDING && expected != ExportStatus.RUNNING) {
            throw new ValidationFailedException("Recovery can only fail PENDING or RUNNING jobs", "status");
        }
        return jdbc.update("update export_job set status = ?, file_name = null, error = ? "
                        + "where id = ? and status = ?",
                ExportStatus.FAILED.name(), error(message), id, expected.name()) == 1;
    }

    private static void requireFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            throw new ValidationFailedException("fileName is required", "fileName");
        }
    }

    private static String error(String message) {
        if (message == null || message.isBlank()) {
            return "export failed";
        }
        return message.length() > 1000 ? message.substring(0, 1000) : message;
    }

    private List<Object> values(ExportJob job, TenantId tenant) {
        ExportScope scope = job.scope();
        return Arrays.asList(
                job.id(), tenant.value(), job.type().name(), job.format().name(), scope.applicationCode(),
                String.join("\n", scope.codes()), scope.all(), job.dialectCode(), job.baseline(), job.status().name(),
                job.fileName(), job.error(), Timestamp.from(job.createdAt()));
    }

    private ExportJob map(ResultSet rs, int rowNum) throws SQLException {
        ExportScope scope = rs.getBoolean("all_scope")
                ? ExportScope.tenant()
                : ExportScope.of(rs.getString("application_code"), codes(rs.getString("codes")));
        return ExportJob.restore(
                rs.getObject("id", UUID.class),
                new TenantId(rs.getObject("tenant_id", UUID.class)),
                ExportType.valueOf(rs.getString("type")),
                ExportFormat.valueOf(rs.getString("format")),
                scope,
                rs.getString("dialect_code"),
                rs.getBoolean("baseline"),
                ExportStatus.valueOf(rs.getString("status")),
                rs.getString("file_name"),
                rs.getString("error"),
                rs.getTimestamp("created_at").toInstant());
    }

    private static List<String> codes(String stored) {
        if (stored == null || stored.isBlank()) {
            return List.of();
        }
        return Arrays.stream(stored.split("\n", -1)).filter(code -> !code.isBlank()).toList();
    }
}
