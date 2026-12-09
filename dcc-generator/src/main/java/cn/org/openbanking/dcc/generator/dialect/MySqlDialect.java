package cn.org.openbanking.dcc.generator.dialect;

import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.shared.DataType;
import org.springframework.stereotype.Component;

/** MySQL conventions, also reused by MySQL-compatible dialects. */
@Component
public class MySqlDialect implements SqlDialect {

    private final String code;
    private final String displayName;

    public MySqlDialect() {
        this("MYSQL", "MySQL");
    }

    protected MySqlDialect(String code, String displayName) {
        this.code = code;
        this.displayName = displayName;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String displayName() {
        return displayName;
    }

    @Override
    public String quote(String identifier) {
        return "`" + identifier.replace("`", "``") + "`";
    }

    @Override
    public String columnType(DataType type, Integer length, Integer precision, Integer scale) {
        if (type == null) {
            return "varchar(255)";
        }
        return switch (type) {
            case STRING, ENUM -> length == null ? "varchar(255)" : "varchar(" + length + ")";
            case INTEGER -> "integer";
            case LONG -> "bigint";
            case DECIMAL -> precision == null ? "decimal"
                    : scale == null ? "decimal(" + precision + ")" : "decimal(" + precision + "," + scale + ")";
            case BOOLEAN -> "tinyint(1)";
            case DATE -> "date";
            case DATETIME -> "timestamp";
            case UUID -> "char(36)";
            case JSON -> "json";
        };
    }

    @Override
    public String tableSuffix(String schema, String table) {
        return "ENGINE=InnoDB DEFAULT CHARSET=utf8mb4";
    }

    @Override
    public String addColumn(String qualifiedTable, String column, String type, boolean nullable, String comment) {
        String literal = DdlComments.literal(comment);
        return "ALTER TABLE " + qualifiedTable + " ADD COLUMN " + quote(column) + " " + type
                + (nullable ? " NULL" : " NOT NULL")
                + (literal.isEmpty() ? "" : " COMMENT '" + literal + "'") + ";";
    }

    @Override
    public String dropColumn(String qualifiedTable, String column) {
        return "ALTER TABLE " + qualifiedTable + " DROP COLUMN " + quote(column) + ";";
    }

    @Override
    public String alterColumn(String qualifiedTable, String column, String type, boolean nullable, String comment) {
        String literal = DdlComments.literal(comment);
        return "ALTER TABLE " + qualifiedTable + " MODIFY COLUMN " + quote(column) + " " + type
                + (nullable ? " NULL" : " NOT NULL")
                + (literal.isEmpty() ? "" : " COMMENT '" + literal + "'") + ";";
    }
}
