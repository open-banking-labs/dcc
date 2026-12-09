package cn.org.openbanking.dcc.domain.export;

import cn.org.openbanking.dcc.domain.materialize.Partitioning;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.List;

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

    /** Clause appended to CREATE TABLE; dialects without native partitioning fail explicitly. */
    default String partitionClause(Partitioning partitioning, String column) {
        throw unsupported("native partitioning");
    }

    /** Child partition statements; MySQL-style dialects inline them in the parent clause. */
    default List<String> createPartitions(String qualifiedTable, String baseTable, Partitioning partitioning,
                                          String column) {
        throw unsupported("partition creation");
    }

    /** One incremental RANGE boundary; unsupported changes must be reported as a manual migration. */
    default String addRangePartition(String qualifiedTable, String partitionName, String from, String to) {
        throw unsupported("ADD RANGE PARTITION");
    }

    private ValidationFailedException unsupported(String operation) {
        return new ValidationFailedException(
                operation + " is not supported by dialect " + code() + "; 需人工迁移（manual migration）", "dialect");
    }
}
