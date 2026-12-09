package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.PartitionType;
import cn.org.openbanking.dcc.domain.materialize.Partitioning;
import cn.org.openbanking.dcc.domain.materialize.PhysicalTable;
import cn.org.openbanking.dcc.domain.materialize.Sharding;
import cn.org.openbanking.dcc.domain.materialize.TablePlacement;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Physical-table expansion and placement diffs; every unsupported change is an explicit manual migration. */
final class PlacementDdl {

    private PlacementDdl() {
    }

    static List<String> create(ArtifactGenerator generator, GenerationInput input, SqlDialect dialect) {
        Materialization materialization = input.materialization();
        TablePlacement placement = materialization.placement();
        if (placement == null) {
            return List.of(generator.generateDdl(input, dialect).content());
        }
        List<String> statements = new ArrayList<>();
        for (PhysicalTable table : placement.physicalTables(materialization.applicationCode(),
                materialization.targetName())) {
            renderTable(generator, input, table, dialect, statements);
        }
        return statements;
    }

    static List<String> alter(ArtifactGenerator generator, GenerationInput before, GenerationInput after,
                              SqlDialect dialect) {
        Materialization previous = before.materialization();
        Materialization next = after.materialization();
        TablePlacement oldPlacement = previous.placement();
        TablePlacement newPlacement = next.placement();
        if (Objects.equals(oldPlacement, newPlacement)) {
            return List.of();
        }
        List<String> statements = new ArrayList<>();
        Set<PhysicalTable> created = shardingChanges(generator, after, oldPlacement, newPlacement, dialect, statements);
        partitioningChanges(oldPlacement, newPlacement, next, dialect, created, statements);
        return statements;
    }

    private static Set<PhysicalTable> shardingChanges(ArtifactGenerator generator, GenerationInput after,
                                                      TablePlacement oldPlacement, TablePlacement newPlacement,
                                                      SqlDialect dialect, List<String> statements) {
        Sharding oldShard = oldPlacement == null ? null : oldPlacement.sharding();
        Sharding newShard = newPlacement == null ? null : newPlacement.sharding();
        if (oldShard == null && newShard == null) {
            return Set.of();
        }
        if (oldShard == null || newShard == null) {
            throw manual("分库分表的增加或移除");
        }
        if (!oldShard.keyField().equals(newShard.keyField())
                || !oldShard.namePattern().equals(newShard.namePattern())) {
            throw manual("分片键或命名模式改变");
        }
        if (oldShard.databaseCount() > newShard.databaseCount()
                || oldShard.tableCountPerDatabase() > newShard.tableCountPerDatabase()) {
            throw manual("分片数减少");
        }
        Materialization previous = after.materialization();
        Set<PhysicalTable> oldTables = new HashSet<>(oldPlacement.physicalTables(previous.applicationCode(),
                previous.targetName()));
        Set<PhysicalTable> created = new HashSet<>();
        for (PhysicalTable table : newPlacement.physicalTables(previous.applicationCode(), previous.targetName())) {
            if (!oldTables.contains(table)) {
                renderTable(generator, after, table, dialect, statements);
                created.add(table);
            }
        }
        return created;
    }

    private static void partitioningChanges(TablePlacement oldPlacement, TablePlacement newPlacement,
                                            Materialization next, SqlDialect dialect, Set<PhysicalTable> created,
                                            List<String> statements) {
        Partitioning oldPartition = oldPlacement == null ? null : oldPlacement.partitioning();
        Partitioning newPartition = newPlacement == null ? null : newPlacement.partitioning();
        if (Objects.equals(oldPartition, newPartition)) {
            return;
        }
        if (oldPartition == null || newPartition == null) {
            throw manual("分区的增加或移除");
        }
        if (!oldPartition.keyField().equals(newPartition.keyField())
                || oldPartition.type() != newPartition.type()
                || !Objects.equals(oldPartition.interval(), newPartition.interval())) {
            throw manual("分区键、类型或区间改变");
        }
        if (newPartition.type() == PartitionType.HASH) {
            throw manual("HASH 分区数变化");
        }
        if (newPartition.type() == PartitionType.LIST) {
            throw manual("LIST 分区值变化");
        }
        List<String> oldBoundaries = oldPartition.rangeBoundaries();
        List<String> newBoundaries = newPartition.rangeBoundaries();
        if (oldBoundaries.isEmpty()) {
            throw manual("替换默认 RANGE 分区");
        }
        if (newBoundaries.size() < oldBoundaries.size()
                || !newBoundaries.subList(0, oldBoundaries.size()).equals(oldBoundaries)) {
            throw manual("RANGE 边界修改或删除");
        }
        for (int index = oldBoundaries.size(); index < newBoundaries.size(); index++) {
            for (PhysicalTable table : newPlacement.physicalTables(next.applicationCode(), next.targetName())) {
                if (created.contains(table)) {
                    continue;
                }
                String name = table.name() + "_p" + index;
                String qualifiedTable = dialect.quote(table.schema()) + "." + dialect.quote(table.name());
                String from = index == 0 ? "MINVALUE" : newBoundaries.get(index - 1);
                statements.add(dialect.addRangePartition(qualifiedTable, name, from, newBoundaries.get(index)));
            }
        }
    }

    private static void renderTable(ArtifactGenerator generator, GenerationInput input, PhysicalTable table,
                                    SqlDialect dialect, List<String> statements) {
        Materialization materialization = input.materialization();
        Partitioning partitioning = materialization.placement() == null
                ? null : materialization.placement().partitioning();
        String clause = partitioning == null ? "" : dialect.partitionClause(partitioning, column(input,
                partitioning.keyField()));
        Materialization single = Materialization.restore(materialization.id(), materialization.entityCode(),
                materialization.entityVersion(), materialization.applicationCode(), materialization.targetKind(),
                table.schema() + "." + table.name(), materialization.fieldMappings(), materialization.omittedFields());
        GenerationInput one = new GenerationInput(input.entity(), single, input.dictionaries());
        statements.add(generator.generateDdl(one, dialect, clause).content());
        if (partitioning != null) {
            String qualified = dialect.quote(table.schema()) + "." + dialect.quote(table.name());
            statements.addAll(dialect.createPartitions(qualified, table.name(), partitioning,
                    column(input, partitioning.keyField())));
        }
    }

    private static String column(GenerationInput input, Code keyField) {
        return input.fields().stream()
                .filter(field -> field.fieldCode().equals(keyField.value()))
                .map(ArtifactField::targetField)
                .findFirst()
                .orElseThrow(() -> new ValidationFailedException(
                        "Placement key field is not mapped: " + keyField.value(), "placement"));
    }

    private static ValidationFailedException manual(String change) {
        return new ValidationFailedException(change + "需人工迁移（manual migration）",
                Map.of("violations", List.of("placement"), "change", change));
    }
}
