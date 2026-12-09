package cn.org.openbanking.dcc.generator.dialect;

import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.materialize.Partitioning;
import cn.org.openbanking.dcc.domain.shared.DataType;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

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

    @Override
    public String addColumn(String qualifiedTable, String column, String type, boolean nullable, String comment) {
        String name = quote(column);
        String statement = "ALTER TABLE " + qualifiedTable + " ADD COLUMN " + name + " " + type
                + (nullable ? "" : " NOT NULL") + ";";
        return withComment(statement, qualifiedTable + "." + name, comment);
    }

    @Override
    public String dropColumn(String qualifiedTable, String column) {
        return "ALTER TABLE " + qualifiedTable + " DROP COLUMN " + quote(column) + ";";
    }

    @Override
    public String alterColumn(String qualifiedTable, String column, String type, boolean nullable, String comment) {
        String name = quote(column);
        String statement = "ALTER TABLE " + qualifiedTable + " ALTER COLUMN " + name + " TYPE " + type + ";"
                + "\nALTER TABLE " + qualifiedTable + " ALTER COLUMN " + name
                + (nullable ? " DROP NOT NULL;" : " SET NOT NULL;");
        return withComment(statement, qualifiedTable + "." + name, comment);
    }

    @Override
    public String partitionClause(Partitioning partitioning, String column) {
        return "PARTITION BY " + partitioning.type().name() + " (" + quote(column) + ")";
    }

    @Override
    public List<String> createPartitions(String qualifiedTable, String baseTable, Partitioning partitioning,
                                         String column) {
        List<String> statements = new ArrayList<>();
        List<String> boundaries = partitioning.rangeBoundaries();
        switch (partitioning.type()) {
            case HASH -> {
                for (int index = 0; index < partitioning.count(); index++) {
                    statements.add("CREATE TABLE " + qualifiedChild(qualifiedTable, baseTable, index)
                            + " PARTITION OF " + qualifiedTable + " FOR VALUES WITH (MODULUS "
                            + partitioning.count() + ", REMAINDER " + index + ");");
                }
            }
            case RANGE -> {
                if (boundaries.isEmpty()) {
                    statements.add(rangeChild(qualifiedTable, baseTable, 0, "MINVALUE", "MAXVALUE"));
                } else {
                    String from = "MINVALUE";
                    for (int index = 0; index < boundaries.size(); index++) {
                        String to = PartitionSql.literal(boundaries.get(index));
                        statements.add(rangeChild(qualifiedTable, baseTable, index, from, to));
                        from = to;
                    }
                    statements.add(rangeChild(qualifiedTable, baseTable, boundaries.size(), from, "MAXVALUE"));
                }
            }
            case LIST -> {
                for (int index = 0; index < partitioning.values().size(); index++) {
                    statements.add("CREATE TABLE " + qualifiedChild(qualifiedTable, baseTable, index)
                            + " PARTITION OF " + qualifiedTable + " FOR VALUES IN ("
                            + PartitionSql.literal(partitioning.values().get(index)) + ");");
                }
            }
        }
        return statements;
    }

    @Override
    public String addRangePartition(String qualifiedTable, String partitionName, String from, String to) {
        String child = qualifiedTable.substring(0, qualifiedTable.lastIndexOf('.') + 1) + quote(partitionName);
        return "CREATE TABLE " + child + " PARTITION OF " + qualifiedTable
                + " FOR VALUES FROM (" + PartitionSql.literal(from) + ") TO (" + PartitionSql.literal(to) + ");";
    }

    @Override
    public boolean supportsPrimaryKeyAlteration() {
        return true;
    }

    @Override
    public String dropPrimaryKey(String qualifiedTable, String tableName) {
        return "ALTER TABLE " + qualifiedTable + " DROP CONSTRAINT IF EXISTS " + quote(tableName + "_pkey") + ";";
    }

    @Override
    public String addPrimaryKey(String qualifiedTable, List<String> columns) {
        return "ALTER TABLE " + qualifiedTable + " ADD PRIMARY KEY ("
                + columns.stream().map(this::quote).reduce((left, right) -> left + ", " + right).orElse("") + ");";
    }

    private String rangeChild(String qualifiedTable, String baseTable, int index, String from, String to) {
        return "CREATE TABLE " + qualifiedChild(qualifiedTable, baseTable, index) + " PARTITION OF " + qualifiedTable
                + " FOR VALUES FROM (" + from + ") TO (" + to + ");";
    }

    private String qualifiedChild(String qualifiedTable, String baseTable, int index) {
        String child = PartitionSql.name(baseTable, index);
        return qualifiedTable.substring(0, qualifiedTable.lastIndexOf('.') + 1) + quote(child);
    }

    private static String withComment(String statement, String qualifiedColumn, String comment) {
        String literal = DdlComments.literal(comment);
        return literal.isEmpty() ? statement
                : statement + "\nCOMMENT ON COLUMN " + qualifiedColumn + " IS '" + literal + "';";
    }
}
