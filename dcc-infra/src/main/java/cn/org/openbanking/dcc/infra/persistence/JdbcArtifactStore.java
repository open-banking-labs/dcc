package cn.org.openbanking.dcc.infra.persistence;

import cn.org.openbanking.dcc.domain.artifact.Artifact;
import cn.org.openbanking.dcc.domain.artifact.ArtifactStore;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

/** JDBC adapter for L4 carriers; every statement is scoped by the current tenant. */
@Repository
public class JdbcArtifactStore implements ArtifactStore {

    private static final String COLUMNS =
            "id, tenant_id, materialization_id, kind, ref, content_hash, created_at";

    private final JdbcTemplate jdbc;
    private final TenantProvider tenants;

    public JdbcArtifactStore(JdbcTemplate jdbc, TenantProvider tenants) {
        this.jdbc = jdbc;
        this.tenants = tenants;
    }

    @Override
    public Artifact save(Artifact artifact) {
        TenantId tenant = tenants.current();
        if (!artifact.tenant().equals(tenant)) {
            throw new ValidationFailedException("Artifact tenant does not match current tenant", "tenant");
        }
        // One carrier row per materialization: replace instead of accumulating duplicates.
        jdbc.update("delete from artifact where tenant_id = ? and materialization_id = ?",
                tenant.value(), artifact.materializationId());
        jdbc.update("insert into artifact (" + COLUMNS + ") values (?, ?, ?, ?, ?, ?, ?)",
                artifact.id(), tenant.value(), artifact.materializationId(), artifact.kind().name(),
                artifact.ref(), artifact.contentHash(), Timestamp.from(artifact.createdAt()));
        return artifact;
    }

    @Override
    public List<Artifact> findByApplication(Code applicationCode) {
        String prefix = applicationCode.value() + ".";
        return jdbc.query("select " + COLUMNS + " from artifact where tenant_id = ? "
                        + "and substring(ref, 1, ?) = ? order by ref, created_at",
                (rs, rowNum) -> new Artifact(rs.getObject("id", UUID.class),
                        new TenantId(rs.getObject("tenant_id", UUID.class)),
                        rs.getObject("materialization_id", UUID.class),
                        TargetKind.valueOf(rs.getString("kind")), rs.getString("ref"),
                        rs.getString("content_hash"), rs.getTimestamp("created_at").toInstant()),
                tenants.current().value(), prefix.length(), prefix);
    }

    @Override
    public void deleteByMaterialization(UUID materializationId) {
        jdbc.update("delete from artifact where tenant_id = ? and materialization_id = ?",
                tenants.current().value(), materializationId);
    }
}
