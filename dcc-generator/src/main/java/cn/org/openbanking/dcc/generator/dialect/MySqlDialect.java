package cn.org.openbanking.dcc.generator.dialect;

import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.materialize.Partitioning;
import cn.org.openbanking.dcc.domain.shared.DataType;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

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
    public String partitionClause(Partitioning partitioning, String column) {
        return switch (partitioning.type()) {
            case HASH -> "PARTITION BY HASH(" + quote(column) + ") PARTITIONS " + partitioning.count();
            case RANGE -> "PARTITION BY RANGE (" + quote(column) + ") (" + partitionDefinitions(partitioning) + ")";
            case LIST -> "PARTITION BY LIST (" + quote(column) + ") (" + partitionDefinitions(partitioning) + ")";
        };
    }

    @Override
    public List<String> createPartitions(String qualifiedTable, String baseTable, Partitioning partitioning,
                                         String column) {
        return List.of();
    }

    @Override
    public String addRangePartition(String qualifiedTable, String partitionName, String from, String to) {
        return "ALTER TABLE " + qualifiedTable + " ADD PARTITION (PARTITION " + partitionName
                + " VALUES LESS THAN (" + PartitionSql.literal(to) + "));";
    }

    @Override
    public boolean supportsPrimaryKeyAlteration() {
        return true;
    }

    @Override
    public String dropPrimaryKey(String qualifiedTable, String tableName) {
        return "ALTER TABLE " + qualifiedTable + " DROP PRIMARY KEY;";
    }

    @Override
    public String addPrimaryKey(String qualifiedTable, List<String> columns) {
        return "ALTER TABLE " + qualifiedTable + " ADD PRIMARY KEY ("
                + columns.stream().map(this::quote).reduce((left, right) -> left + ", " + right).orElse("") + ");";
    }

    @Override
    public boolean supportsHashRepartition() {
        return true;
    }

    @Override
    public String repartitionHash(String qualifiedTable, String column, int partitions) {
        return "ALTER TABLE " + qualifiedTable + " PARTITION BY HASH(" + quote(column) + ") PARTITIONS "
                + partitions + ";";
    }

    private static String partitionDefinitions(Partitioning partitioning) {
        List<String> definitions = new ArrayList<>();
        if (partitioning.type() == cn.org.openbanking.dcc.domain.materialize.PartitionType.RANGE) {
            List<String> boundaries = partitioning.rangeBoundaries();
            for (int index = 0; index < boundaries.size(); index++) {
                definitions.add("PARTITION " + PartitionSql.name("p", index) + " VALUES LESS THAN ("
                        + PartitionSql.literal(boundaries.get(index)) + ")");
            }
            definitions.add("PARTITION " + PartitionSql.name("p", boundaries.size())
                    + " VALUES LESS THAN (MAXVALUE)");
        } else {
            for (int index = 0; index < partitioning.values().size(); index++) {
                definitions.add("PARTITION " + PartitionSql.name("p", index) + " VALUES IN ("
                        + PartitionSql.literal(partitioning.values().get(index)) + ")");
            }
        }
        return String.join(", ", definitions);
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
