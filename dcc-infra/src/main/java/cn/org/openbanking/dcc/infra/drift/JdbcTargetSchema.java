package cn.org.openbanking.dcc.infra.drift;

import cn.org.openbanking.dcc.domain.artifact.TargetSchema;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.Set;

/** Reads the physical target structure through JDBC; only table and column names are inspected. */
@Component
@ConditionalOnProperty(name = JdbcTargetSchema.URL_PROPERTY)
@Conditional(JdbcTargetSchema.NonBlankUrlCondition.class)
public class JdbcTargetSchema implements TargetSchema {

    private static final Logger log = LoggerFactory.getLogger(JdbcTargetSchema.class);

    static final String URL_PROPERTY = "dcc.drift.target.url";

    private static final String TABLE_EXISTS =
            "select count(*) from information_schema.tables where table_schema = ? and table_name = ?";
    private static final String COLUMNS =
            "select column_name from information_schema.columns where table_schema = ? and table_name = ? "
                    + "order by ordinal_position";

    private final String url;
    private final String username;
    private final String password;

    public JdbcTargetSchema(@Value("${dcc.drift.target.url}") String url,
                            @Value("${dcc.drift.target.username:}") String username,
                            @Value("${dcc.drift.target.password:}") String password) {
        this.url = url;
        this.username = username == null ? "" : username;
        this.password = password == null ? "" : password;
    }

    @Override
    public boolean tableExists(String schema, String table) {
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement(TABLE_EXISTS)) {
            statement.setString(1, schema);
            statement.setString(2, table);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next() && rows.getLong(1) > 0;
            }
        } catch (SQLException error) {
            log.warn("Cannot inspect target table {}.{}: {} (SQLState={})", schema, table,
                    error.getClass().getSimpleName(), error.getSQLState());
            throw new IllegalStateException("Cannot inspect target table " + schema + "." + table, error);
        }
    }

    @Override
    public Set<String> columns(String schema, String table) {
        Set<String> names = new LinkedHashSet<>();
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement(COLUMNS)) {
            statement.setString(1, schema);
            statement.setString(2, table);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    names.add(rows.getString(1));
                }
            }
        } catch (SQLException error) {
            log.warn("Cannot inspect target columns of {}.{}: {} (SQLState={})", schema, table,
                    error.getClass().getSimpleName(), error.getSQLState());
            throw new IllegalStateException("Cannot inspect target columns of " + schema + "." + table, error);
        }
        return names;
    }

    private Connection open() throws SQLException {
        return DriverManager.getConnection(url, username, password);
    }

    /** An explicitly empty URL means the feature is off, even though the property is present. */
    public static final class NonBlankUrlCondition implements Condition {

        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            String value = context.getEnvironment().getProperty(URL_PROPERTY);
            return value != null && !value.isBlank();
        }
    }
}
