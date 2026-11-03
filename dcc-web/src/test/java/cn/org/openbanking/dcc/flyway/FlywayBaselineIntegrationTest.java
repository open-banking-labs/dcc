package cn.org.openbanking.dcc.flyway;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
class FlywayBaselineIntegrationTest {

    private static final String BASELINE_VERSION = "20261103161833";

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @BeforeEach
    void resetSchema() throws SQLException {
        try (Connection connection = connection();
                Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA public CASCADE");
            statement.execute("CREATE SCHEMA public");
        }
    }

    @Test
    void freshDatabaseAppliesTheConsolidatedBaseline() {
        Flyway flyway = flyway();

        assertThat(flyway.migrate().migrationsExecuted).isEqualTo(1);

        MigrationInfo[] applied = flyway.info().applied();
        assertThat(applied).hasSize(1);
        assertThat(applied[0].getVersion().getVersion()).isEqualTo(BASELINE_VERSION);
        assertThat(applied[0].getType().isBaseline()).isFalse();
        assertThat(applied[0].getDescription()).isEqualTo("baseline");
    }

    @Test
    void existingSchemaIsBaselinedWithoutReapplyingTheBaselineScript() throws SQLException {
        flyway().migrate();
        try (Connection connection = connection();
                Statement statement = connection.createStatement()) {
            statement.execute("DROP TABLE flyway_schema_history");
        }

        Flyway rebaselined = flyway();
        assertThat(rebaselined.migrate().migrationsExecuted).isZero();

        MigrationInfo[] applied = rebaselined.info().applied();
        assertThat(applied).hasSize(1);
        assertThat(applied[0].getVersion().getVersion()).isEqualTo(BASELINE_VERSION);
        assertThat(applied[0].getType().isBaseline()).isTrue();
    }

    private static Flyway flyway() {
        return Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations(
                        "classpath:db/migration/ddl",
                        "classpath:db/migration/dml",
                        "classpath:db/migration/function",
                        "classpath:db/migration/index")
                .baselineVersion(BASELINE_VERSION)
                .baselineOnMigrate(true)
                .validateOnMigrate(true)
                .outOfOrder(false)
                .load();
    }

    private static Connection connection() throws SQLException {
        return DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
