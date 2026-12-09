package cn.org.openbanking.dcc.generator;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * L4 anchor gate: every non-DDL carrier exposes the same model hash as the DDL header plus the
 * {@code entity@version} that produced it, so an artifact can be traced back to an L2 version.
 */
class ArtifactAnchorTest {

    private final GeneratorFixture fixture = new GeneratorFixture();
    private final ArtifactGenerator generator = GeneratorFixture.generator();

    private String modelAnchor() {
        return "model@sha256:" + fixture.entity.contentHash();
    }

    private String entityAnchor() {
        return fixture.entity.code().value() + "@" + fixture.entity.version();
    }

    @Test
    void dtoCarriesModelAndEntityAnchors() {
        String content = generator.generate(fixture.input("customer"), Format.DTO).content();

        assertThat(content).startsWith("// generated from " + modelAnchor()
                + "\n// entity@version: " + entityAnchor() + "\n"
                + "package cn.org.openbanking.dcc.generated.crm;\n");
        assertThat(content).contains(modelAnchor());
    }

    @Test
    void validationCarriesModelAndEntityAnchors() {
        String content = generator.generate(fixture.input("customer"), Format.VALIDATION).content();

        assertThat(content).startsWith("// generated from " + modelAnchor()
                + "\n// entity@version: " + entityAnchor() + "\n"
                + "package cn.org.openbanking.dcc.generated.crm;\n");
        assertThat(content).contains(modelAnchor());
    }

    @Test
    void openApiCarriesModelAndEntityExtensionFields() {
        String content = generator.generate(fixture.input("GET /customers/{id}"), Format.OPENAPI).content();
        Object document = TestJson.parse(content);

        assertThat(TestJson.string(TestJson.get(document, "x-dcc-model"))).isEqualTo(modelAnchor());
        assertThat(TestJson.string(TestJson.get(document, "x-dcc-entity"))).isEqualTo(entityAnchor());
        assertThat(TestJson.string(TestJson.get(document, "openapi"))).isEqualTo("3.1.0");
    }
}
