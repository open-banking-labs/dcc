package cn.org.openbanking.dcc.domain.export;

import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

/** ADR-0011: one pluggable SQL dialect; implementations must not depend on Spring. */
public interface SqlDialect {

    /** Stable code stored on export jobs and returned by the capability catalog. */
    String code();

    /** Human-readable name for clients. */
    String displayName();

    /** Quotes an identifier, escaping any quote character used by this dialect. */
    String quote(String identifier);

    /** Physical column type for a logical field. */
    String columnType(DataType type, Integer length, Integer precision, Integer scale);

    /** Options appended after the closing parenthesis of a CREATE TABLE, or empty. */
    String tableSuffix(String schema, String table);

    /** ALTER migration operations. Dialects that cannot perform one keep the explicit failure. */
    default String addColumn(String qualifiedTable, String column, String type, boolean nullable, String comment) {
        throw unsupported("ADD COLUMN");
    }

    default String dropColumn(String qualifiedTable, String column) {
        throw unsupported("DROP COLUMN");
    }

    default String alterColumn(String qualifiedTable, String column, String type, boolean nullable, String comment) {
        throw unsupported("ALTER COLUMN type");
    }

    private ValidationFailedException unsupported(String operation) {
        return new ValidationFailedException(
                operation + " is not supported by dialect " + code() + "; use a manual migration", "dialect");
    }
}
