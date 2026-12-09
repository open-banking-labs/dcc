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

    /** True when this dialect can express a primary-key replacement with plain ALTER statements. */
    default boolean supportsPrimaryKeyAlteration() {
        return false;
    }

    /**
     * Drops the existing primary key. {@code tableName} is the unqualified physical table name,
     * used by dialects whose constraint names are derived from it (PostgreSQL).
     */
    default String dropPrimaryKey(String qualifiedTable, String tableName) {
        throw unsupported("DROP PRIMARY KEY");
    }

    /** Adds a primary key over the mapped identity columns. */
    default String addPrimaryKey(String qualifiedTable, List<String> columns) {
        throw unsupported("ADD PRIMARY KEY");
    }

    /** True when this dialect can rebuild HASH partitions with one ALTER statement. */
    default boolean supportsHashRepartition() {
        return false;
    }

    /** Rebuilds a table with the target HASH partition count; implementations must warn about data rebuild. */
    default String repartitionHash(String qualifiedTable, String column, int partitions) {
        throw unsupported("HASH repartition");
    }

    private ValidationFailedException unsupported(String operation) {
        return new ValidationFailedException(
                operation + " is not supported by dialect " + code() + "; 需人工迁移（manual migration）", "dialect");
    }
}
