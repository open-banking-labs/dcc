package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.ddl.DdlScriptRenderer;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.export.DialectRegistry;
import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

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
                ? "CREATE TABLE " + qualified(materialization)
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
        String table = qualified(next);
        String oldKey = primaryKey(before);
        String newKey = primaryKey(after);
        if (!Objects.equals(oldKey, newKey)) {
            throw new ValidationFailedException(
                    "Primary key changes require a manual migration: " + oldKey + " -> " + newKey,
                    Map.of("violations", List.of("identity"), "from", String.valueOf(oldKey),
                            "to", String.valueOf(newKey)));
        }

        Map<String, ArtifactField> oldColumns = byTarget(before);
        Map<String, ArtifactField> newColumns = byTarget(after);
        List<String> statements = new ArrayList<>(PlacementDdl.alter(generator, beforeInput, afterInput, dialect));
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

        String header = "-- generated from model@sha256:" + to.contentHash() + "\n"
                + "-- 升级 " + from.code().value() + " " + from.version() + " -> " + to.version()
                + " (" + dialect.code() + ")\n";
        String sql = header + String.join("\n", statements) + (statements.isEmpty() ? "" : "\n");
        String description = "ALTER TABLE " + table + " " + from.version() + " -> " + to.version();
        return new Rendered(sql, description);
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

    private static String primaryKey(List<ArtifactField> fields) {
        return fields.stream().filter(ArtifactField::identity)
                .map(ArtifactField::targetField).findFirst().orElse(null);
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

    private static String qualified(Materialization materialization) {
        String schema = materialization.applicationCode().value();
        String table = materialization.targetName();
        int separator = table.lastIndexOf('.');
        if (separator > 0 && separator < table.length() - 1) {
            schema = table.substring(0, separator);
            table = table.substring(separator + 1);
        }
        return schema + "." + table;
    }
}
