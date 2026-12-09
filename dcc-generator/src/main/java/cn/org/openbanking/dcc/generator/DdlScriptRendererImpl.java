package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.ddl.DdlScriptRenderer;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.export.DialectRegistry;
import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.PhysicalTable;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.shared.Code;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Renders CREATE/ALTER migration scripts from two frozen L2 versions and their L3 projections. */
@Component
public final class DdlScriptRendererImpl implements DdlScriptRenderer {

    private final ArtifactGenerator generator;
    private final DialectRegistry dialects;
    private final DictionaryRepository dictionaries;

    public DdlScriptRendererImpl(ArtifactGenerator generator, DialectRegistry dialects,
                                 DictionaryRepository dictionaries) {
        this.generator = generator;
        this.dialects = dialects;
        this.dictionaries = dictionaries;
    }

    @Override
    public Rendered renderCreate(LogicalEntity entity, Materialization materialization, String dialectCode) {
        SqlDialect dialect = dialects.require(dialectCode);
        List<String> statements = PlacementDdl.create(generator, input(entity, materialization), dialect);
        String description = materialization.placement() == null
                ? "CREATE TABLE " + qualified(materialization, dialect)
                : "CREATE TABLE " + materialization.targetName() + " (" + statements.size() + " physical objects)";
        return new Rendered(String.join("\n", statements), description);
    }

    @Override
    public Rendered renderAlter(LogicalEntity from, Materialization previous, LogicalEntity to,
                                Materialization next, String dialectCode) {
        SqlDialect dialect = dialects.require(dialectCode);
        GenerationInput beforeInput = input(from, previous);
        GenerationInput afterInput = input(to, next);
        List<ArtifactField> before = beforeInput.fields();
        List<ArtifactField> after = afterInput.fields();
        String table = qualified(next, dialect);
        List<String> oldIdentity = identityTargets(before);
        List<String> newIdentity = identityTargets(after);
        boolean primaryKeyChanged = !new LinkedHashSet<>(oldIdentity).equals(new LinkedHashSet<>(newIdentity));
        String header = header(from, to, dialect);

        Optional<PlacementDdl.ReviewPlan> review = PlacementDdl.review(generator, beforeInput, afterInput, dialect);
        if (review.isPresent()) {
            return new Rendered(header + review.get().script(), review.get().description(), true);
        }
        if (primaryKeyChanged && !dialect.supportsPrimaryKeyAlteration()) {
            return primaryKeyReview(header, dialect, table, oldIdentity, newIdentity);
        }

        List<TableRef> primaryKeyTables = primaryKeyChanged
                ? primaryKeyTables(previous, next, dialect) : List.of();
        Map<String, ArtifactField> oldColumns = byTarget(before);
        Map<String, ArtifactField> newColumns = byTarget(after);
        List<String> statements = new ArrayList<>();
        for (TableRef target : primaryKeyTables) {
            statements.add(dialect.dropPrimaryKey(target.qualified(), target.name()));
        }
        statements.addAll(PlacementDdl.alter(generator, beforeInput, afterInput, dialect));
        for (ArtifactField field : after) {
            ArtifactField old = oldColumns.get(field.targetField());
            if (old == null) {
                statements.add(dialect.addColumn(table, field.targetField(), type(dialect, field),
                        field.nullable(), comment(to, field)));
            }
        }
        for (ArtifactField field : before) {
            if (!newColumns.containsKey(field.targetField())) {
                statements.add(dialect.dropColumn(table, field.targetField()));
            }
        }
        for (ArtifactField field : after) {
            ArtifactField old = oldColumns.get(field.targetField());
            if (old != null && changed(old, field)) {
                statements.add(dialect.alterColumn(table, field.targetField(), type(dialect, field),
                        field.nullable(), comment(to, field)));
            }
        }
        for (TableRef target : primaryKeyTables) {
            statements.add(dialect.addPrimaryKey(target.qualified(), newIdentity));
        }

        String sql = header + String.join("\n", statements) + (statements.isEmpty() ? "" : "\n");
        String description = "ALTER TABLE " + table + " " + from.version() + " -> " + to.version();
        return new Rendered(sql, description);
    }

    private static String header(LogicalEntity from, LogicalEntity to, SqlDialect dialect) {
        return "-- generated from model@sha256:" + to.contentHash() + "\n"
                + "-- 升级 " + from.code().value() + " " + from.version() + " -> " + to.version()
                + " (" + dialect.code() + ")\n";
    }

    /**
     * Dialects without native primary-key ALTER support still get a reviewable plan instead of a
     * hard failure: the plan explains the exact change and the steps a DBA must take.
     */
    private static Rendered primaryKeyReview(String header, SqlDialect dialect, String table,
                                             List<String> oldIdentity, List<String> newIdentity) {
        String oldKey = columnList(oldIdentity, dialect);
        String newKey = columnList(newIdentity, dialect);
        List<String> lines = new ArrayList<>();
        lines.add("-- requires-review: 主键变化需人工迁移");
        lines.add("-- 表：" + table + "；方言：" + dialect.code()
                + " 无法生成 DROP/ADD PRIMARY KEY DDL，未生成可执行语句。");
        lines.add("-- 旧主键：(" + oldKey + ") -> 新主键：(" + newKey + ")");
        lines.add("-- 建议步骤：");
        lines.add("-- 1. 停机备份，确认新主键列 NOT NULL 且取值唯一。");
        lines.add("-- 2. 手工删除旧主键约束。");
        lines.add("-- 3. 手工执行 ALTER TABLE " + table + " ADD PRIMARY KEY (" + newKey + ")。");
        lines.add("-- 4. 校验应用访问与唯一性约束后恢复流量。");
        String description = "PRIMARY KEY " + oldKey + " -> " + newKey + " 需人工复核";
        return new Rendered(header + String.join("\n", lines) + "\n", description, true);
    }

    private static List<TableRef> primaryKeyTables(Materialization previous, Materialization next,
                                                   SqlDialect dialect) {
        if (next.placement() == null || next.placement().sharding() == null) {
            return List.of(new TableRef(qualified(next, dialect), baseName(next)));
        }
        Set<String> existing = new HashSet<>();
        if (previous.placement() != null) {
            for (PhysicalTable table : previous.placement().physicalTables(previous.applicationCode(),
                    previous.targetName())) {
                existing.add(table.schema() + "." + table.name());
            }
        }
        List<TableRef> tables = new ArrayList<>();
        for (PhysicalTable table : next.placement().physicalTables(next.applicationCode(), next.targetName())) {
            if (existing.contains(table.schema() + "." + table.name())) {
                tables.add(new TableRef(dialect.quote(table.schema()) + "." + dialect.quote(table.name()),
                        table.name()));
            }
        }
        return tables;
    }

    private record TableRef(String qualified, String name) {
    }

    private GenerationInput input(LogicalEntity entity, Materialization materialization) {
        Map<Code, DictionaryItem> items = new LinkedHashMap<>();
        for (LogicalField field : entity.fields()) {
            if (field.dictionaryCode() != null) {
                dictionaries.findByCode(field.dictionaryCode()).ifPresent(item -> items.put(item.code(), item));
            }
        }
        return new GenerationInput(entity, materialization, items);
    }

    private static Map<String, ArtifactField> byTarget(List<ArtifactField> fields) {
        Map<String, ArtifactField> result = new LinkedHashMap<>();
        for (ArtifactField field : fields) {
            result.put(field.targetField(), field);
        }
        return result;
    }

    private static List<String> identityTargets(List<ArtifactField> fields) {
        return fields.stream().filter(ArtifactField::identity)
                .map(ArtifactField::targetField).toList();
    }

    private static String columnList(List<String> columns, SqlDialect dialect) {
        return columns.stream().map(dialect::quote)
                .reduce((left, right) -> left + ", " + right).orElse("（无）");
    }

    private static boolean changed(ArtifactField old, ArtifactField next) {
        return !Objects.equals(old.dataType(), next.dataType())
                || !Objects.equals(old.length(), next.length())
                || !Objects.equals(old.precision(), next.precision())
                || !Objects.equals(old.scale(), next.scale())
                || old.nullable() != next.nullable();
    }

    private static String type(SqlDialect dialect, ArtifactField field) {
        return dialect.columnType(field.dataType(), field.length(), field.precision(), field.scale());
    }

    private static String comment(LogicalEntity entity, ArtifactField field) {
        return entity.field(new Code(field.fieldCode()))
                .map(LogicalField::description)
                .filter(text -> text != null && !text.isBlank())
                .orElseGet(() -> entity.field(new Code(field.fieldCode()))
                        .map(LogicalField::name).orElse(field.targetField()));
    }

    private static String qualified(Materialization materialization, SqlDialect dialect) {
        String schema = materialization.applicationCode().value();
        String table = materialization.targetName();
        int separator = table.lastIndexOf('.');
        if (separator > 0 && separator < table.length() - 1) {
            schema = table.substring(0, separator);
            table = table.substring(separator + 1);
        }
        return dialect.quote(schema) + "." + dialect.quote(table);
    }

    private static String baseName(Materialization materialization) {
        String table = materialization.targetName();
        int separator = table.lastIndexOf('.');
        return separator >= 0 && separator < table.length() - 1 ? table.substring(separator + 1) : table;
    }
}
