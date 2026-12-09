package cn.org.openbanking.dcc.generator;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** T-05 · S-04: Java record DTO with mapped field types. */
class DtoGenerationTest {

    private final GeneratorFixture fixture = new GeneratorFixture();
    private final ArtifactGenerator generator = GeneratorFixture.generator();

    @Test
    void rendersRecordWithMappedTypes() {
        GeneratedFile file = generator.generate(fixture.input("customer"), Format.DTO);

        assertThat(file.name()).isEqualTo("Customer.java");
        assertThat(file.mediaType()).isEqualTo("text/x-java-source");
        assertThat(file.content()).contains("package cn.org.openbanking.dcc.generated.crm;");
        assertThat(file.content()).contains("public record Customer(");
        assertThat(file.content()).contains("java.util.UUID id,");
        assertThat(file.content()).contains("String mobile,");
        assertThat(file.content()).contains("java.math.BigDecimal totalAmount");
        assertThat(file.content()).contains("String label");
    }

    @Test
    void generatedRecordHasNoTrailingComma() {
        String content = generator.generate(fixture.input("customer"), Format.DTO).content();

        assertThat(content).doesNotContain("label\n\n)");
        assertThat(content).contains("String label\n) {");
    }
}
