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

    /** Production wiring: the default dialect comes from the registry, not a hardcoded class. */
    @Autowired
    public ArtifactGenerator(ArtifactFormatRegistry formats, DialectRegistry dialects) {
        this(formats, dialects.require(DEFAULT_DIALECT_CODE));
    }

    public ArtifactGenerator(ArtifactFormatRegistry formats, SqlDialect dialect) {
        this.formats = Objects.requireNonNull(formats, "formats");
        this.dialect = Objects.requireNonNull(dialect, "dialect");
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

    /** Physical-table DDL may add a native partition clause; only the DDL handler owns that detail. */
    public GeneratedFile generateDdl(GenerationInput input, SqlDialect targetDialect, String partitionClause) {
        ArtifactFormatHandler handler = formats.require(Format.DDL);
        if (!(handler instanceof DdlFormatHandler ddl)) {
            throw new IllegalStateException("Registered DDL handler cannot render partitions: "
                    + handler.getClass().getName());
        }
        return ddl.render(input, targetDialect, partitionClause);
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
