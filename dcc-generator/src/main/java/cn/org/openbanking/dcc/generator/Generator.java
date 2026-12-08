package cn.org.openbanking.dcc.generator;

import java.util.List;

/** Stateless facade used by callers that only need a renderer per format. */
public final class Generator {

    private static final ArtifactGenerator DEFAULT = new ArtifactGenerator();

    private Generator() {
    }

    public static GeneratedFile generate(GenerationInput input, Format format) {
        return DEFAULT.generate(input, format);
    }

    public static List<GeneratedFile> generateAll(GenerationInput input) {
        return DEFAULT.generateAll(input);
    }
}
