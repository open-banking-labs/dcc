package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.export.SqlDialect;

import java.util.List;

/** Stateless facade used by callers that only need a renderer per format. */
public final class Generator {

    private static final ArtifactGenerator DEFAULT = new ArtifactGenerator();

    private Generator() {
    }

    public static GeneratedFile generate(GenerationInput input, Format format) {
        return DEFAULT.generate(input, format);
    }

    public static GeneratedFile generate(GenerationInput input, Format format, SqlDialect dialect) {
        return DEFAULT.generate(input, format, dialect);
    }

    public static List<GeneratedFile> generateAll(GenerationInput input) {
        return DEFAULT.generateAll(input);
    }

    public static List<GeneratedFile> generateAll(GenerationInput input, SqlDialect dialect) {
        return java.util.Arrays.stream(Format.values()).map(format -> generate(input, format, dialect)).toList();
    }
}
