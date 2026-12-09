package cn.org.openbanking.dcc.generator;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/** Module boundary and external-template checks from the spec's completion definition. */
class GeneratorLayoutTest {

    private final GeneratorFixture fixture = new GeneratorFixture();
    private final ArtifactGenerator generator = GeneratorFixture.generator();

    @Test
    void generatorDoesNotDependOnLowerAdaptersOrInfrastructure() throws IOException {
        List<String> sources;
        try (Stream<Path> paths = Files.walk(Path.of("src/main/java"))) {
            sources = paths.filter(path -> path.toString().endsWith(".java"))
                    .map(path -> {
                        try {
                            return Files.readString(path);
                        } catch (IOException e) {
                            throw new IllegalStateException(e);
                        }
                    }).toList();
        }

        assertThat(sources).isNotEmpty();
        for (String source : sources) {
            assertThat(source).doesNotContain("cn.org.openbanking.dcc.infra")
                    .doesNotContain("cn.org.openbanking.dcc.adapter")
                    .doesNotContain("lombok")
                    .doesNotContain("java.nio.file.Files")
                    .doesNotContain("java.io.FileOutputStream");
        }
    }

    @Test
    void templatesAreExternalToClasspathSources() {
        for (String template : List.of("ddl.sql.tpl", "openapi.json.tpl", "dto.java.tpl", "validation.java.tpl")) {
            assertThat(getClass().getClassLoader().getResource("templates/" + template)).isNotNull();
        }
    }

    @Test
    void validationFormatProducesAFile() {
        GeneratedFile file = generator.generate(fixture.input("customer"), Format.VALIDATION);

        assertThat(file.name()).isEqualTo("CustomerValidator.java");
        assertThat(file.content()).contains("public final class CustomerValidator");
        assertThat(file.sha256()).isNotBlank();
    }
}
