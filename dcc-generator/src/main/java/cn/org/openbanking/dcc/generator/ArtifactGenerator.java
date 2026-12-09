package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.export.DialectRegistry;
import cn.org.openbanking.dcc.domain.export.SqlDialect;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/** Deterministic dispatch to the registered renderer for one artifact format. */
@Component
public final class ArtifactGenerator {

    public static final String DEFAULT_DIALECT_CODE = "POSTGRESQL";

    private final ArtifactFormatRegistry formats;
    private final SqlDialect dialect;
    private final List<DdlRenderer> ddlRenderers;

    /** Production wiring: the default dialect comes from the registry, not a hardcoded class. */
    @Autowired
    public ArtifactGenerator(ArtifactFormatRegistry formats, DialectRegistry dialects,
                             List<DdlRenderer> ddlRenderers) {
        this(formats, dialects.require(DEFAULT_DIALECT_CODE), ddlRenderers);
    }

    public ArtifactGenerator(ArtifactFormatRegistry formats, SqlDialect dialect, List<DdlRenderer> ddlRenderers) {
        this.formats = Objects.requireNonNull(formats, "formats");
        this.dialect = Objects.requireNonNull(dialect, "dialect");
        this.ddlRenderers = List.copyOf(Objects.requireNonNull(ddlRenderers, "ddlRenderers"));
    }

    public GeneratedFile generate(GenerationInput input, Format format) {
        return generate(input, format, dialect);
    }

    public GeneratedFile generate(GenerationInput input, Format format, SqlDialect targetDialect) {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(targetDialect, "dialect");
        return formats.require(format).render(input, targetDialect);
    }

    public List<GeneratedFile> generateAll(GenerationInput input) {
        return formats.formats().stream().map(format -> generate(input, format)).toList();
    }

    public GeneratedFile generateDdl(GenerationInput input) {
        return generateDdl(input, dialect);
    }

    public GeneratedFile generateDdl(GenerationInput input, SqlDialect targetDialect) {
        return generateDdl(input, targetDialect, "");
    }

    /** Physical-table DDL may add a native partition clause; the injected renderer owns that detail. */
    public GeneratedFile generateDdl(GenerationInput input, SqlDialect targetDialect, String partitionClause) {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(targetDialect, "dialect");
        for (DdlRenderer renderer : ddlRenderers) {
            ArtifactFormatHandler handler = Objects.requireNonNull(renderer.handler(), "renderer.handler");
            if (handler.format() == Format.DDL) {
                return renderer.render(input, targetDialect, partitionClause);
            }
        }
        throw new IllegalStateException("No DDL renderer registered");
    }

    public GeneratedFile generateOpenApi(GenerationInput input) {
        return generate(input, Format.OPENAPI);
    }

    public GeneratedFile generateDto(GenerationInput input) {
        return generate(input, Format.DTO);
    }

    public GeneratedFile generateValidation(GenerationInput input) {
        return generate(input, Format.VALIDATION);
    }
}
