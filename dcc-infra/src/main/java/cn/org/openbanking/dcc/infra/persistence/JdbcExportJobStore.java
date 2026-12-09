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
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** JDBC export job store; every read and write is bound to the current tenant. */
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
