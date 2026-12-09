package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.catalog.EnumValue;
import cn.org.openbanking.dcc.domain.export.SqlDialect;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** OpenAPI 3.1 carrier with one operation and one component schema. */
@Component
public final class OpenApiFormatHandler implements ArtifactFormatHandler {

    private static final Pattern OPERATION = Pattern.compile(
            "(?i)^(GET|POST|PUT|PATCH|DELETE|HEAD|OPTIONS)\\s+(/\\S*)$");

    private final TemplateRenderer templates;
    private final JavaTypeStrategy javaTypes;
    private final OpenApiTypeStrategy openApiTypes;

    public OpenApiFormatHandler(TemplateRenderer templates, JavaTypeStrategy javaTypes,
                                OpenApiTypeStrategy openApiTypes) {
        this.templates = Objects.requireNonNull(templates, "templates");
        this.javaTypes = Objects.requireNonNull(javaTypes, "javaTypes");
        this.openApiTypes = Objects.requireNonNull(openApiTypes, "openApiTypes");
    }

    @Override
    public Format format() {
        return Format.OPENAPI;
    }

    @Override
    public GeneratedFile render(GenerationInput input, SqlDialect dialect) {
        Objects.requireNonNull(input, "input");
        ApiTarget target = parseTarget(input.materialization().targetName());
        String schemaName = Names.className(input.entity().code().value());
        String schemaRef = "#/components/schemas/" + schemaName;

        Map<String, Object> properties = new TreeMap<>();
        List<String> required = new ArrayList<>();
        for (ArtifactField field : input.fields(javaTypes, openApiTypes)) {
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
                "modelHeader", Json.quote(input.modelHeader()),
                "entityRef", Json.quote(input.entityRef()),
                "paths", Json.write(paths),
                "schemas", Json.write(schemas));
        return new GeneratedFile(input.entity().code().value() + ".openapi.json",
                Format.OPENAPI.mediaType(), content);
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
