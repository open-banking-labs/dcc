package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.export.SqlDialect;
import org.springframework.stereotype.Component;

import java.util.Objects;

/** Java record DTO; every type is fully qualified so no imports are needed. */
@Component
public final class DtoFormatHandler implements ArtifactFormatHandler {

    private final TemplateRenderer templates;
    private final JavaTypeStrategy javaTypes;
    private final OpenApiTypeStrategy openApiTypes;

    public DtoFormatHandler(TemplateRenderer templates, JavaTypeStrategy javaTypes,
                            OpenApiTypeStrategy openApiTypes) {
        this.templates = Objects.requireNonNull(templates, "templates");
        this.javaTypes = Objects.requireNonNull(javaTypes, "javaTypes");
        this.openApiTypes = Objects.requireNonNull(openApiTypes, "openApiTypes");
    }

    @Override
    public Format format() {
        return Format.DTO;
    }

    @Override
    public GeneratedFile render(GenerationInput input, SqlDialect dialect) {
        Objects.requireNonNull(input, "input");
        String name = Names.className(input.entity().code().value());
        String content = templates.process("dto.java",
                "packageName", JavaArtifactViews.packageName(input),
                "name", name,
                "modelHeader", input.modelHeader(),
                "entityRef", input.entityRef(),
                "fields", JavaArtifactViews.fieldViews(input, javaTypes, openApiTypes));
        return new GeneratedFile(name + ".java", Format.DTO.mediaType(), content);
    }
}
