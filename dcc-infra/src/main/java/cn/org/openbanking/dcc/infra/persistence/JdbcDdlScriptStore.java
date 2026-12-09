package cn.org.openbanking.dcc.infra.persistence;

import cn.org.openbanking.dcc.domain.ddl.DdlScript;
import cn.org.openbanking.dcc.domain.ddl.DdlScriptStore;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Tenant-scoped JDBC store; the database unique keys make repeated inserts idempotent. */
@Repository
public class JdbcDdlScriptStore implements DdlScriptStore {

    private static final String COLUMNS = "id, tenant_id, application_code, target_ref, entity_code, "
            + "from_version, to_version, script_version, description, dialect_code, script, checksum, "
            + "requires_review, created_at";

    private final JdbcTemplate jdbc;
    private final TenantProvider tenants;

    public JdbcDdlScriptStore(JdbcTemplate jdbc, TenantProvider tenants) {
        this.jdbc = jdbc;
        this.tenants = tenants;
    }

    @Override
    public DdlScript save(DdlScript script) {
        TenantId tenant = tenants.current();
        if (!script.tenant().equals(tenant)) {
            throw new ValidationFailedException("DDL script tenant does not match current tenant", "tenant");
        }
        DdlScript existing = findChange(script.applicationCode(), script.targetRef(), script.entityCode(),
                script.fromVersion(), script.toVersion()).orElse(null);
        if (existing != null) {
            return existing;
        }
        try {
            jdbc.update("insert into ddl_script (" + COLUMNS + ") values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    script.id(), tenant.value(), script.applicationCode(), script.targetRef(), script.entityCode(),
                    script.fromVersion(), script.toVersion(), script.scriptVersion(), script.description(),
                    script.dialectCode(), script.script(), script.checksum(), script.requiresReview(),
                    Timestamp.from(script.createdAt()));
        } catch (DuplicateKeyException conflict) {
            return findChange(script.applicationCode(), script.targetRef(), script.entityCode(),
                    script.fromVersion(), script.toVersion()).orElseThrow(() -> conflict);
        }
        return script;
    }

    @Override
    public List<DdlScript> findByTarget(String applicationCode, String targetRef) {
        return jdbc.query("select " + COLUMNS + " from ddl_script where tenant_id = ? "
                        + "and application_code = ? and target_ref = ? "
                        + "order by script_version", this::map,
                tenants.current().value(), applicationCode, targetRef);
    }

    @Override
    public List<DdlScript> findAll() {
        return jdbc.query("select " + COLUMNS + " from ddl_script where tenant_id = ? "
                + "order by application_code, target_ref, script_version", this::map, tenants.current().value());
    }

    private Optional<DdlScript> findChange(String application, String targetRef, String entityCode,
                                           String fromVersion, String toVersion) {
        String sql = "select " + COLUMNS + " from ddl_script where tenant_id = ? "
                + "and application_code = ? and target_ref = ? and entity_code = ? "
                + "and to_version = ? and ((from_version = ?) or (from_version is null and ? is null))";
        List<DdlScript> rows = jdbc.query(sql, this::map, tenants.current().value(), application, targetRef,
                entityCode, toVersion, fromVersion, fromVersion);
        return rows.stream().findFirst();
    }

    private DdlScript map(ResultSet rs, int rowNum) throws SQLException {
        return new DdlScript(
                rs.getObject("id", UUID.class),
                new TenantId(rs.getObject("tenant_id", UUID.class)),
                rs.getString("application_code"),
                rs.getString("target_ref"),
                rs.getString("entity_code"),
                rs.getString("from_version"),
                rs.getString("to_version"),
                rs.getString("script_version"),
                rs.getString("description"),
                rs.getString("dialect_code"),
                rs.getString("script"),
                rs.getString("checksum"),
                rs.getBoolean("requires_review"),
                rs.getTimestamp("created_at").toInstant());
    }
}
