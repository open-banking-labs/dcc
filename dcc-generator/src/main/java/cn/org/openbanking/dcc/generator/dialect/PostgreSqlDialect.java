package cn.org.openbanking.dcc.generator.dialect;

import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.shared.DataType;
import org.springframework.stereotype.Component;

/** The historical DDL output: double quotes, native UUID/JSONB, no table options. */
@Component
public final class PostgreSqlDialect implements SqlDialect {

    @Override
    public String code() {
        return "POSTGRESQL";
    }

    @Override
    public String displayName() {
        return "PostgreSQL";
    }

    @Override
    public String quote(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    @Override
    public String columnType(DataType type, Integer length, Integer precision, Integer scale) {
        if (type == null) {
            return "varchar";
        }
        return switch (type) {
            case STRING, ENUM -> length == null ? "varchar" : "varchar(" + length + ")";
            case INTEGER -> "integer";
            case LONG -> "bigint";
            case DECIMAL -> precision == null ? "numeric"
                    : scale == null ? "numeric(" + precision + ")" : "numeric(" + precision + "," + scale + ")";
            case BOOLEAN -> "boolean";
            case DATE -> "date";
            case DATETIME -> "timestamp";
            case UUID -> "uuid";
            case JSON -> "jsonb";
        };
    }

    @Override
    public String tableSuffix(String schema, String table) {
        return "";
    }
}
