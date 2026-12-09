package cn.org.openbanking.dcc.infra;

import cn.org.openbanking.dcc.infra.drift.JdbcTargetSchema;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JdbcTargetSchemaTest {

    @Test
    void readsTablesAndColumnsFromInformationSchema() throws Exception {
        String url = "jdbc:h2:mem:drift-" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        try (Connection connection = DriverManager.getConnection(url, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("create table public.drift_check (id integer not null, mobile varchar(32))");
        }

        JdbcTargetSchema schema = new JdbcTargetSchema(url, "sa", "");

        assertThat(schema.tableExists("public", "drift_check")).isTrue();
        assertThat(schema.tableExists("public", "no_such_table")).isFalse();
        assertThat(schema.columns("public", "drift_check")).containsExactlyInAnyOrder("id", "mobile");
        assertThat(schema.columns("public", "no_such_table")).isEmpty();
    }
}
