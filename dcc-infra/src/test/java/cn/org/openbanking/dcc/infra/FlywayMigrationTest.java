package cn.org.openbanking.dcc.infra;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** S-05: baseline migration is repeatable and creates every table. */
@SpringBootTest
class FlywayMigrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void migratingTwiceExecutesNoAdditionalStatements() {
        flyway.migrate();
        var second = flyway.migrate();

        assertThat(second.migrationsExecuted).isZero();
        List<String> tables = jdbc.queryForList(
                "select table_name from information_schema.tables where lower(table_schema) = 'public'",
                String.class);
        assertThat(tables).contains(
                "tenant", "concept", "concept_alias", "dictionary_item", "dictionary_enum_value",
                "logical_entity", "logical_entity_version", "entity_field_projection",
                "materialization", "artifact", "reference", "change_request", "ddl_script");
        List<String> ddlColumns = jdbc.queryForList(
                "select column_name from information_schema.columns where lower(table_name) = 'ddl_script'",
                String.class);
        assertThat(ddlColumns).contains("requires_review");
    }
}
