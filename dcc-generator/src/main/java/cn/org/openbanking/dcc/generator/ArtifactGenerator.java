package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.catalog.EnumValue;
import cn.org.openbanking.dcc.domain.export.DialectRegistry;
import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.shared.Code;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Renders one deterministic in-memory carrier per format from a generation context. */
@Component
public final class ArtifactGenerator {

    private static final Pattern OPERATION = Pattern.compile(
            "(?i)^(GET|POST|PUT|PATCH|DELETE|HEAD|OPTIONS)\\s+(/\\S*)$");
    private static final String PACKAGE_PREFIX = "cn.org.openbanking.dcc.generated.";
    public static final String DEFAULT_DIALECT_CODE = "POSTGRESQL";

    private final TemplateRenderer templates;
    private final SqlDialect dialect;

    /** Production wiring: the default dialect comes from the registry, not a hardcoded class. */
    @Autowired
    public ArtifactGenerator(TemplateRenderer templates, DialectRegistry dialects) {
        this(templates, dialects.require(DEFAULT_DIALECT_CODE));
    }

    public ArtifactGenerator(TemplateRenderer templates, SqlDialect dialect) {
        this.templates = Objects.requireNonNull(templates, "templates");
        this.dialect = Objects.requireNonNull(dialect, "dialect");
    }

    public GeneratedFile generate(GenerationInput input, Format format) {
        return generate(input, format, dialect);
    }

    public GeneratedFile generate(GenerationInput input, Format format, SqlDialect targetDialect) {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(format, "format");
        return switch (format) {
            case DDL -> generateDdl(input, targetDialect);
            case OPENAPI -> generateOpenApi(input);
            case DTO -> generateDto(input);
            case VALIDATION -> generateValidation(input);
        };
    }

    public List<GeneratedFile> generateAll(GenerationInput input) {
        return Arrays.stream(Format.values()).map(format -> generate(input, format)).toList();
    }

    /** CREATE TABLE: schema from an explicit "schema.table" name, otherwise the application code. */
    public GeneratedFile generateDdl(GenerationInput input) {
        return generateDdl(input, dialect);
    }

    public GeneratedFile generateDdl(GenerationInput input, SqlDialect targetDialect) {
        return generateDdl(input, targetDialect, "");
    }

    /** Same CREATE TABLE template, with an optional dialect-specific native partition clause. */
    public GeneratedFile generateDdl(GenerationInput input, SqlDialect targetDialect, String partitionClause) {
        Objects.requireNonNull(targetDialect, "dialect");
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
            columns.add("  " + targetDialect.quote(field.targetField()) + " "
                    + targetDialect.columnType(field.dataType(), field.length(), field.precision(), field.scale())
                    + (field.nullable() ? "" : " NOT NULL"));
            if (field.identity()) {
                primaryKey = targetDialect.quote(field.targetField());
            }
        }

        String suffix = targetDialect.tableSuffix(schema, table);
        String content = templates.process("ddl.sql",
                "modelRef", input.modelHeader(),
                "qualified", targetDialect.quote(schema) + "." + targetDialect.quote(table),
                "columns", String.join(",\n", columns),
                "primaryKey", primaryKey,
                "tableSuffix", suffix == null || suffix.isBlank() ? "" : " " + suffix.trim(),
                "partitionClause", partitionClause == null || partitionClause.isBlank()
                        ? "" : " " + partitionClause.trim());
        return new GeneratedFile(table + ".sql", Format.DDL.mediaType(), content);
    }

    /** OpenAPI 3.1 document with a single operation and one component schema. */
    public GeneratedFile generateOpenApi(GenerationInput input) {
        ApiTarget target = parseTarget(input.materialization().targetName());
        String schemaName = Names.className(input.entity().code().value());
        String schemaRef = "#/components/schemas/" + schemaName;

        Map<String, Object> properties = new TreeMap<>();
        List<String> required = new ArrayList<>();
        for (ArtifactField field : input.fields()) {
            Map<String, Object> property = new LinkedHashMap<>();
            property.put("type", field.openApiType());
            if (field.openApiFormat() != null) {
                property.put("format", field.openApiFormat());
            }
            if ("string".equals(field.openApiType()) && field.length() != null) {
                property.put("maxLength", field.length());
            }
            if (field.pattern() != null) {
                property.put("pattern", field.pattern());
            }
            if (!field.enumValues().isEmpty()) {
                List<String> values = field.enumValues().stream().map(EnumValue::code).sorted().toList();
                property.put("enum", values);
            }
            property.put("x-field-code", field.fieldCode());
            properties.put(field.targetField(), property);
            if (!field.nullable()) {
                required.add(field.targetField());
            }
        }
        Collections.sort(required);

        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        schema.put("required", required);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("description", "OK");
        response.put("content", Map.of("application/json", Map.of("schema", Map.of("$ref", schemaRef))));

        Map<String, Object> operation = new LinkedHashMap<>();
        operation.put("operationId", Names.javaIdentifier(schemaName + "_" + target.method().toLowerCase(Locale.ROOT)));
        operation.put("summary", input.entity().name());
        operation.put("responses", Map.of("200", response));
        if (target.method().equals("POST") || target.method().equals("PUT") || target.method().equals("PATCH")) {
            operation.put("requestBody", Map.of("required", true,
                    "content", Map.of("application/json", Map.of("schema", Map.of("$ref", schemaRef)))));
        }

        Map<String, Object> pathItem = new TreeMap<>();
        pathItem.put(target.method().toLowerCase(Locale.ROOT), operation);
        Map<String, Object> paths = new TreeMap<>();
        paths.put(target.path(), pathItem);

        Map<String, Object> info = new LinkedHashMap<>();
        info.put("title", input.entity().name());
        info.put("version", input.entity().version().toString());
        info.put("description", input.modelHeader());

        Map<String, Object> schemas = new TreeMap<>();
        schemas.put(schemaName, schema);

        String content = templates.process("openapi.json",
                "version", Json.quote("3.1.0"),
                "info", Json.write(info),
                "paths", Json.write(paths),
                "schemas", Json.write(schemas));
        return new GeneratedFile(input.entity().code().value() + ".openapi.json",
                Format.OPENAPI.mediaType(), content);
    }

    /** Java record DTO; every type is fully qualified so no imports are needed. */
    public GeneratedFile generateDto(GenerationInput input) {
        String name = Names.className(input.entity().code().value());
        String content = templates.process("dto.java",
                "packageName", packageName(input),
                "name", name,
                "fields", fieldViews(input));
        return new GeneratedFile(name + ".java", Format.DTO.mediaType(), content);
    }

    /** Minimal Java validator for the dictionary constraints carried by the field views. */
    public GeneratedFile generateValidation(GenerationInput input) {
        String dto = Names.className(input.entity().code().value());
        String name = dto + "Validator";
        String content = templates.process("validation.java",
                "packageName", packageName(input),
                "name", name,
                "dto", dto,
                "fields", fieldViews(input));
        return new GeneratedFile(name + ".java", Format.VALIDATION.mediaType(), content);
    }

    private static List<Map<String, Object>> fieldViews(GenerationInput input) {
        List<Map<String, Object>> views = new ArrayList<>();
        for (ArtifactField field : input.fields()) {
            Map<String, Object> view = new LinkedHashMap<>();
            view.put("type", field.javaType());
            view.put("name", field.javaName());
            view.put("javaName", field.javaName());
            view.put("targetField", field.targetField());
            view.put("required", field.required());
            view.put("stringType", "String".equals(field.javaType()));
            view.put("maxLength", field.maxLength());
            view.put("javaPattern", field.javaPattern());
            views.add(view);
        }
        return views;
    }

    private static String packageName(GenerationInput input) {
        Code application = input.materialization().applicationCode();
        return PACKAGE_PREFIX + application.value().replaceAll("[^a-z0-9.]", "_");
    }

    private static ApiTarget parseTarget(String targetName) {
        String text = targetName == null ? "" : targetName.trim();
        Matcher matcher = OPERATION.matcher(text);
        if (matcher.matches()) {
            return new ApiTarget(matcher.group(1).toUpperCase(Locale.ROOT), matcher.group(2));
        }
        return new ApiTarget("POST", "/" + text);
    }

    private record ApiTarget(String method, String path) {
    }
}
