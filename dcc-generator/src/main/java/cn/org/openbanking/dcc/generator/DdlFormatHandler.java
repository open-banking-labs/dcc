package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.export.SqlDialect;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** CREATE TABLE carrier, including the optional dialect-native partition clause. */
@Component
public final class DdlFormatHandler implements ArtifactFormatHandler, DdlRenderer {

    private final TemplateRenderer templates;

    public DdlFormatHandler(TemplateRenderer templates) {
        this.templates = Objects.requireNonNull(templates, "templates");
    }

    @Override
    public Format format() {
        return Format.DDL;
    }

    @Override
    public GeneratedFile render(GenerationInput input, SqlDialect dialect) {
        return render(input, dialect, "");
    }

    @Override
    public ArtifactFormatHandler handler() {
        return this;
    }

    @Override
    public GeneratedFile render(GenerationInput input, SqlDialect dialect, String partitionClause) {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(dialect, "dialect");
        String schema = input.materialization().applicationCode().value();
        String table = input.materialization().targetName();
        int separator = table.lastIndexOf('.');
        if (separator > 0 && separator < table.length() - 1) {
            schema = table.substring(0, separator);
            table = table.substring(separator + 1);
        }

        List<String> columns = new ArrayList<>();
        String primaryKey = "";
        for (ArtifactField field : input.fields()) {
            columns.add("  " + dialect.quote(field.targetField()) + " "
                    + dialect.columnType(field.dataType(), field.length(), field.precision(), field.scale())
                    + (field.nullable() ? "" : " NOT NULL"));
            if (field.identity()) {
                primaryKey = dialect.quote(field.targetField());
            }
        }

        String suffix = dialect.tableSuffix(schema, table);
        String content = templates.process("ddl.sql",
                "modelRef", input.modelHeader(),
                "qualified", dialect.quote(schema) + "." + dialect.quote(table),
                "columns", String.join(",\n", columns),
                "primaryKey", primaryKey,
                "tableSuffix", suffix == null || suffix.isBlank() ? "" : " " + suffix.trim(),
                "partitionClause", partitionClause == null || partitionClause.isBlank()
                        ? "" : " " + partitionClause.trim());
        return new GeneratedFile(table + ".sql", Format.DDL.mediaType(), content);
    }
}
