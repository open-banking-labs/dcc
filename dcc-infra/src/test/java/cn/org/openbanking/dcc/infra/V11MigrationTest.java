package cn.org.openbanking.dcc.infra;

import org.flywaydb.core.Flyway;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** V11 must deduplicate carriers before it can enforce one artifact row per materialization. */
class V11MigrationTest {

    private static final Instant OLDER = Instant.parse("2024-01-01T00:00:00Z");
    private static final Instant NEWER = Instant.parse("2024-01-02T00:00:00Z");

    @Test
    void removesDuplicateCarriersKeepingNewestThenIdAndAddsOptimisticLockColumn() {
        JdbcDataSource dataSource = dataSource();
        migrate(dataSource, "10");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        UUID materializationId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID older = UUID.fromString("00000000-0000-4000-8000-000000000001");
        UUID newerSmall = UUID.fromString("00000000-0000-4000-8000-000000000002");
        UUID newerLarge = UUID.fromString("00000000-0000-4000-8000-000000000003");
        insertArtifact(jdbc, tenantId, materializationId, older, OLDER);
        insertArtifact(jdbc, tenantId, materializationId, newerSmall, NEWER);
        insertArtifact(jdbc, tenantId, materializationId, newerLarge, NEWER);

        migrate(dataSource, "latest");

        assertThat(jdbc.queryForObject("select count(*) from artifact where materialization_id = ?",
                Integer.class, materializationId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select id from artifact where materialization_id = ?",
                UUID.class, materializationId)).isEqualTo(newerLarge);
        assertThat(jdbc.queryForObject("select count(*) from information_schema.columns "
                        + "where lower(table_name) = 'materialization' and lower(column_name) = 'row_version'",
                Integer.class)).isEqualTo(1);

        UUID rowId = UUID.randomUUID();
        jdbc.update("insert into materialization (id, tenant_id, entity_code, entity_version, application_code, "
                        + "target_kind, target_name, content, content_hash) "
                        + "values (?, ?, 'customer', '1.1.0', 'crm', 'TABLE', ?, '{}', 'sha256:x')",
                rowId, tenantId, "t_" + rowId);
        assertThat(jdbc.queryForObject("select row_version from materialization where id = ?", Long.class, rowId))
                .isZero();

        assertThatThrownBy(() -> insertArtifact(jdbc, tenantId, materializationId, UUID.randomUUID(), NEWER))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static JdbcDataSource dataSource() {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:v11_" + UUID.randomUUID()
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        return dataSource;
    }

    private static void migrate(JdbcDataSource dataSource, String target) {
        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .target(target)
                .load()
                .migrate();
    }

    private static void insertArtifact(JdbcTemplate jdbc, UUID tenantId, UUID materializationId, UUID id,
                                       Instant createdAt) {
        jdbc.update("insert into artifact (id, tenant_id, materialization_id, kind, ref, content_hash, created_at) "
                        + "values (?, ?, ?, 'TABLE', 'crm.customer', ?, ?)",
                id, tenantId, materializationId, "sha256:" + id, Timestamp.from(createdAt));
    }
}
