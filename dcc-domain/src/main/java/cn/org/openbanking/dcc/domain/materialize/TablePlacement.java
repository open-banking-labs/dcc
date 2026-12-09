package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.ArrayList;
import java.util.List;

/** Optional L3 placement: sharding and/or native partitioning, derived from one logical target. */
public record TablePlacement(Sharding sharding, Partitioning partitioning) {

    public TablePlacement {
        if (sharding == null && partitioning == null) {
            throw new ValidationFailedException("Placement requires sharding or partitioning", "placement");
        }
    }

    public List<PhysicalTable> physicalTables(Code applicationCode, String targetName) {
        String schema = applicationCode.value();
        String base = targetName;
        int separator = targetName.lastIndexOf('.');
        if (separator > 0 && separator < targetName.length() - 1) {
            schema = targetName.substring(0, separator);
            base = targetName.substring(separator + 1);
        }
        if (sharding == null) {
            return List.of(PhysicalTable.single(schema, base));
        }
        List<PhysicalTable> tables = new ArrayList<>();
        for (int database = 0; database < sharding.databaseCount(); database++) {
            String databaseSchema = schema + "_" + database;
            for (int table = 0; table < sharding.tableCountPerDatabase(); table++) {
                tables.add(new PhysicalTable(databaseSchema, sharding.physicalName(base, database, table),
                        database, table));
            }
        }
        return List.copyOf(tables);
    }
}
