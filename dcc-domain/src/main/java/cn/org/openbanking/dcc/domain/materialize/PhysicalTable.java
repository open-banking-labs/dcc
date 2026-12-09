package cn.org.openbanking.dcc.domain.materialize;

/** One generated physical table location; database indices are part of the schema name. */
public record PhysicalTable(String schema, String name, int databaseIndex, int tableIndex) {

    public PhysicalTable {
        if (schema == null || schema.isBlank() || name == null || name.isBlank()) {
            throw new IllegalArgumentException("Physical table requires a schema and a name");
        }
    }

    public static PhysicalTable single(String schema, String name) {
        return new PhysicalTable(schema, name, -1, -1);
    }
}
