package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.export.SqlDialect;
import org.springframework.stereotype.Component;

import java.util.Objects;

/** Minimal Java validator for the dictionary constraints carried by the field views. */
@Component
public final class ValidationFormatHandler implements ArtifactFormatHandler {

    private final TemplateRenderer templates;
    private final JavaTypeStrategy javaTypes;
    private final OpenApiTypeStrategy openApiTypes;

    public ValidationFormatHandler(TemplateRenderer templates, JavaTypeStrategy javaTypes,
                                   OpenApiTypeStrategy openApiTypes) {
        this.templates = Objects.requireNonNull(templates, "templates");
        this.javaTypes = Objects.requireNonNull(javaTypes, "javaTypes");
        this.openApiTypes = Objects.requireNonNull(openApiTypes, "openApiTypes");
    }

    @Override
    public Format format() {
        return Format.VALIDATION;
    }

    @Override
    public GeneratedFile render(GenerationInput input, SqlDialect dialect) {
        Objects.requireNonNull(input, "input");
        String dto = Names.className(input.entity().code().value());
        String name = dto + "Validator";
        String content = templates.process("validation.java",
                "packageName", JavaArtifactViews.packageName(input),
                "name", name,
                "dto", dto,
                "modelHeader", input.modelHeader(),
                "entityRef", input.entityRef(),
                "fields", JavaArtifactViews.fieldViews(input, javaTypes, openApiTypes));
        return new GeneratedFile(name + ".java", Format.VALIDATION.mediaType(), content);
    }
}
