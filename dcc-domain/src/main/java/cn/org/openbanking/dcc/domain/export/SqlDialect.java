package cn.org.openbanking.dcc.domain.export;

import cn.org.openbanking.dcc.domain.shared.DataType;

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
}
