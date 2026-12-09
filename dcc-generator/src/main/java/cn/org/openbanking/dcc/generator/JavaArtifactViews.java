package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.shared.Code;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Shared DTO/validator template views, resolved through the injected type strategies. */
final class JavaArtifactViews {

    private static final String PACKAGE_PREFIX = "cn.org.openbanking.dcc.generated.";

    private JavaArtifactViews() {
    }

    static String packageName(GenerationInput input) {
        Code application = input.materialization().applicationCode();
        return PACKAGE_PREFIX + application.value().replaceAll("[^a-z0-9.]", "_");
    }

    static List<Map<String, Object>> fieldViews(GenerationInput input, JavaTypeStrategy javaTypes,
                                                OpenApiTypeStrategy openApiTypes) {
        List<Map<String, Object>> views = new ArrayList<>();
        for (ArtifactField field : input.fields(javaTypes, openApiTypes)) {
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
}
