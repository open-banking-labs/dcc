package cn.org.openbanking.dcc.generator.dialect;

import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.shared.DataType;
import org.springframework.stereotype.Component;

/** Oracle conventions: VARCHAR2, NUMBER, CHAR(36) UUIDs and CLOB JSON. */
@Component
public final class OracleDialect implements SqlDialect {

    @Override
    public String code() {
        return "ORACLE";
    }

    @Override
    public String displayName() {
        return "Oracle";
    }

    @Override
    public String quote(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    @Override
    public String columnType(DataType type, Integer length, Integer precision, Integer scale) {
        if (type == null) {
            return "varchar2(255)";
        }
        return switch (type) {
            case STRING, ENUM -> length == null ? "varchar2(255)" : "varchar2(" + length + ")";
            case INTEGER -> "number(10)";
            case LONG -> "number(19)";
            case DECIMAL -> precision == null ? "number"
                    : scale == null ? "number(" + precision + ")" : "number(" + precision + "," + scale + ")";
            case BOOLEAN -> "number(1)";
            case DATE -> "date";
            case DATETIME -> "timestamp";
            case UUID -> "char(36)";
            case JSON -> "clob";
        };
    }

    @Override
    public String tableSuffix(String schema, String table) {
        return "";
    }

    @Override
    public String addColumn(String qualifiedTable, String column, String type, boolean nullable, String comment) {
        String name = quote(column);
        String statement = "ALTER TABLE " + qualifiedTable + " ADD (" + name + " " + type
                + (nullable ? "" : " NOT NULL") + ");";
        String literal = DdlComments.literal(comment);
        return literal.isEmpty() ? statement
                : statement + "\nCOMMENT ON COLUMN " + qualifiedTable + "." + name + " IS '" + literal + "';";
    }

    @Override
    public String dropColumn(String qualifiedTable, String column) {
        return "ALTER TABLE " + qualifiedTable + " DROP COLUMN " + quote(column) + ";";
    }
}
