package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.export.ExportSource;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.export.ExportScope;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared view types and helpers for the built-in export templates. */
final class ExportViews {

    private static final Pattern OPERATION = Pattern.compile(
            "(?i)^(GET|POST|PUT|PATCH|DELETE|HEAD|OPTIONS)\\s+(/\\S*)$");

    private ExportViews() {
    }

    record ApiView(String applicationCode, String method, String path, String targetName, String modelRef,
                   String modelHash, List<FieldView> fields) {
    }

    record FieldView(String field, String type, String required, String constraints, String description) {
    }

    static List<ApiView> apiViews(ExportSource source) {
        return source.apiMaterializations().stream().map(artifact -> {
            LogicalEntity entity = artifact.entity();
            GenerationInput input = new GenerationInput(entity, artifact.materialization(), artifact.dictionaries());
            List<FieldView> fields = input.fields().stream()
                    .map(field -> new FieldView(field.targetField(), field.openApiType(),
                            field.required() ? "是" : "否", constraints(field), description(entity, field.fieldCode())))
                    .toList();
            ApiTarget target = target(artifact.materialization().targetName());
            return new ApiView(artifact.materialization().applicationCode().value(), target.method(), target.path(),
                    artifact.materialization().targetName(), entity.code().value() + "@" + entity.version(),
                    entity.contentHash(), fields);
        }).toList();
    }

    static RenderedExport text(String fileName, String content) {
        return new RenderedExport(fileName, content.getBytes(StandardCharsets.UTF_8));
    }

    private static String description(LogicalEntity entity, String fieldCode) {
        return entity.fields().stream()
                .filter(field -> field.code().value().equals(fieldCode))
                .map(field -> field.description() == null ? "" : field.description())
                .findFirst().orElse("");
    }

    private static String constraints(ArtifactField field) {
        List<String> parts = new java.util.ArrayList<>();
        if (field.length() != null) {
            parts.add("长度 " + field.length());
        }
        if (field.precision() != null) {
            parts.add("精度 " + field.precision());
        }
        if (field.scale() != null) {
            parts.add("小数 " + field.scale());
        }
        if (field.pattern() != null) {
            parts.add("正则 " + field.pattern());
        }
        if (!field.enumValues().isEmpty()) {
            parts.add("枚举 " + String.join(",", field.enumValues().stream()
                    .map(value -> value.code()).toList()));
        }
        return parts.isEmpty() ? "-" : String.join("；", parts);
    }

    private static ApiTarget target(String targetName) {
        Matcher matcher = OPERATION.matcher(targetName == null ? "" : targetName.trim());
        if (matcher.matches()) {
            return new ApiTarget(matcher.group(1).toUpperCase(Locale.ROOT), matcher.group(2));
        }
        return new ApiTarget("POST", "/" + (targetName == null ? "" : targetName.trim()));
    }

    private record ApiTarget(String method, String path) {
    }
}
