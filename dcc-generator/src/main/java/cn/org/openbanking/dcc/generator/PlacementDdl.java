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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Physical-table expansion and placement diffs; every unsupported change is an explicit manual migration. */
final class PlacementDdl {

    /** A plan that must be reviewed by a human before it is executed. */
    record ReviewPlan(String script, String description) {
    }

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
        partitioningChanges(oldPlacement, newPlacement, after, dialect, created, statements);
        return statements;
    }

    /**
     * Reviews placement changes before {@link #alter} runs. Shrinkage and HASH repartitioning on
     * dialects without native support become review plans instead of partial, unsafe DDL.
     */
    static Optional<ReviewPlan> review(ArtifactGenerator generator, GenerationInput before,
                                       GenerationInput after, SqlDialect dialect) {
        TablePlacement oldPlacement = before.materialization().placement();
        TablePlacement newPlacement = after.materialization().placement();
        if (Objects.equals(oldPlacement, newPlacement)) {
            return Optional.empty();
        }
        Sharding oldShard = oldPlacement == null ? null : oldPlacement.sharding();
        Sharding newShard = newPlacement == null ? null : newPlacement.sharding();
        if (oldShard != null && newShard != null
                && oldShard.keyField().equals(newShard.keyField())
                && oldShard.namePattern().equals(newShard.namePattern())
                && (oldShard.databaseCount() > newShard.databaseCount()
                || oldShard.tableCountPerDatabase() > newShard.tableCountPerDatabase())) {
            return Optional.of(shrinkPlan(generator, before, after, dialect));
        }
        Partitioning oldPartition = oldPlacement == null ? null : oldPlacement.partitioning();
        Partitioning newPartition = newPlacement == null ? null : newPlacement.partitioning();
        if (oldPartition != null && newPartition != null
                && oldPartition.type() == PartitionType.HASH
                && newPartition.type() == PartitionType.HASH
                && oldPartition.keyField().equals(newPartition.keyField())
                && !Objects.equals(oldPartition.count(), newPartition.count())
                && !dialect.supportsHashRepartition()) {
            return Optional.of(hashReviewPlan(before, after, dialect));
        }
        return Optional.empty();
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
                                            GenerationInput after, SqlDialect dialect, Set<PhysicalTable> created,
                                            List<String> statements) {
        Materialization next = after.materialization();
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
            String column = column(after, newPartition.keyField());
            for (PhysicalTable table : newPlacement.physicalTables(next.applicationCode(), next.targetName())) {
                if (created.contains(table)) {
                    continue;
                }
                String qualifiedTable = dialect.quote(table.schema()) + "." + dialect.quote(table.name());
                statements.add("-- 注意：ALTER TABLE ... PARTITION BY HASH 会重建分区，请先备份并在停机窗口执行。");
                statements.add(dialect.repartitionHash(qualifiedTable, column, newPartition.count()));
            }
            return;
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

    private static ReviewPlan shrinkPlan(ArtifactGenerator generator, GenerationInput before,
                                         GenerationInput after, SqlDialect dialect) {
        Materialization previous = before.materialization();
        Materialization next = after.materialization();
        TablePlacement oldPlacement = previous.placement();
        TablePlacement newPlacement = next.placement();
        Sharding oldShard = oldPlacement.sharding();
        Sharding newShard = newPlacement.sharding();
        String transition = oldShard.databaseCount() + "x" + oldShard.tableCountPerDatabase()
                + " -> " + newShard.databaseCount() + "x" + newShard.tableCountPerDatabase();
        List<PhysicalTable> oldTables = oldPlacement.physicalTables(previous.applicationCode(),
                previous.targetName());
        List<PhysicalTable> newTables = newPlacement.physicalTables(next.applicationCode(), next.targetName());
        Set<String> newNames = newTables.stream().map(PlacementDdl::physicalKey)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<String> columns = copyColumns(before, after, dialect);

        List<String> lines = new ArrayList<>();
        lines.add("-- shrink_plan: 分片缩减 " + transition);
        lines.add("-- 需人工复核（requiresReview）：本脚本包含数据搬迁步骤，不得直接在生产执行。");
        lines.add("-- 前提：停机窗口或双写已开启；旧表已备份；分片键与命名模式未变化。");
        lines.add("-- 步骤 1/4：创建新布局物理表（若不存在；与旧布局重名的表请跳过对应 CREATE）。");
        lines.addAll(create(generator, after, dialect));
        lines.add("-- 步骤 2/4：从旧分片复制数据（显式列清单）；按分片键重新计算目标分片，避免主键冲突。");
        for (PhysicalTable source : oldTables) {
            PhysicalTable target = destination(source, newTables, newShard);
            if (physicalKey(source).equals(physicalKey(target))) {
                lines.add("-- 旧表 " + qualified(source, dialect) + " 已是新布局的一部分，无需自复制。");
                continue;
            }
            String columnList = String.join(", ", columns);
            lines.add("INSERT INTO " + qualified(target, dialect) + " (" + columnList + ")\n"
                    + "SELECT " + columnList + " FROM " + qualified(source, dialect) + ";");
        }
        lines.add("-- 步骤 3/4：分批执行 INSERT，校验行数、校验和与双写一致性。");
        lines.add("-- 步骤 4/4：切换读写并确认无流量后，再手工执行以下 DROP（当前仅作为注释保留）。");
        for (PhysicalTable oldTable : oldTables) {
            if (!newNames.contains(physicalKey(oldTable))) {
                lines.add("-- DROP TABLE " + qualified(oldTable, dialect) + ";");
            }
        }
        return new ReviewPlan(String.join("\n", lines) + "\n", "shrink_plan: 分片缩减 " + transition);
    }

    private static ReviewPlan hashReviewPlan(GenerationInput before, GenerationInput after, SqlDialect dialect) {
        Materialization previous = before.materialization();
        Materialization next = after.materialization();
        Partitioning oldPartition = previous.placement().partitioning();
        Partitioning newPartition = next.placement().partitioning();
        String transition = oldPartition.count() + " -> " + newPartition.count();
        List<String> lines = new ArrayList<>();
        lines.add("-- requires-review: HASH 分区数变化 " + transition);
        lines.add("-- 表：" + next.targetName() + "；方言：" + dialect.code()
                + " 不支持原地 HASH 重分区，未生成可执行 DDL。");
        lines.add("-- 建议步骤：");
        lines.add("-- 1. 记录旧分区/子分区清单、行数与校验和。");
        lines.add("-- 2. 按 PARTITIONS " + newPartition.count() + " 创建新布局表与子分区。");
        lines.add("-- 3. 开启双写并把存量数据迁移到新布局，校验行数与校验和。");
        lines.add("-- 4. 切换读写到新布局并观察。");
        lines.add("-- 5. 确认稳定后归档并下线旧表。");
        return new ReviewPlan(String.join("\n", lines) + "\n",
                "HASH 分区数 " + transition + " 需人工复核");
    }

    private static PhysicalTable destination(PhysicalTable source, List<PhysicalTable> targets,
                                              Sharding targetShard) {
        int database = source.databaseIndex() % targetShard.databaseCount();
        int table = source.tableIndex() % targetShard.tableCountPerDatabase();
        return targets.stream()
                .filter(candidate -> candidate.databaseIndex() == database && candidate.tableIndex() == table)
                .findFirst()
                .orElseThrow(() -> new ValidationFailedException(
                        "分片缩减计划找不到目标物理表", Map.of("violations", List.of("placement"),
                                "database", database, "table", table)));
    }

    private static List<String> copyColumns(GenerationInput before, GenerationInput after, SqlDialect dialect) {
        Set<String> oldColumns = before.fields().stream().map(ArtifactField::targetField)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        List<String> columns = after.fields().stream()
                .map(ArtifactField::targetField)
                .filter(oldColumns::contains)
                .map(dialect::quote)
                .toList();
        if (columns.isEmpty()) {
            throw new ValidationFailedException("分片缩减计划没有可复制的列",
                    Map.of("violations", List.of("placement"), "change", "分片缩减"));
        }
        return columns;
    }

    private static String qualified(PhysicalTable table, SqlDialect dialect) {
        return dialect.quote(table.schema()) + "." + dialect.quote(table.name());
    }

    private static String physicalKey(PhysicalTable table) {
        return table.schema() + "." + table.name();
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
                table.schema() + "." + table.name(), materialization.fieldMappings(), materialization.omittedFields(),
                null, materialization.dialectCode());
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
