package cn.org.openbanking.dcc.generator;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** T-04 · S-03: valid OpenAPI 3.1 JSON, path/method convention, dictionary constraints, stable order. */
class OpenApiGenerationTest {

    private final GeneratorFixture fixture = new GeneratorFixture();
    private final ArtifactGenerator generator = GeneratorFixture.generator();

    @Test
    void rendersValidJsonWithParsedOperation() {
        GeneratedFile file = generator.generate(fixture.input("GET /customers/{id}"), Format.OPENAPI);

        assertThat(file.mediaType()).isEqualTo("application/json");
        Object document = TestJson.parse(file.content());
        assertThat(TestJson.string(TestJson.get(document, "openapi"))).isEqualTo("3.1.0");
        assertThat(TestJson.string(TestJson.get(document, "info", "version"))).isEqualTo("1.2.0");
        assertThat(TestJson.get(document, "paths", "/customers/{id}", "get")).isInstanceOf(Map.class);
        assertThat(TestJson.string(TestJson.get(document, "components", "schemas", "Customer", "type")))
                .isEqualTo("object");
    }

    @Test
    void schemaPropertiesCarryDictionaryConstraints() {
        Object document = TestJson.parse(
                generator.generate(fixture.input("GET /customers/{id}"), Format.OPENAPI).content());
        Map<String, Object> properties = TestJson.object(
                TestJson.get(document, "components", "schemas", "Customer", "properties"));

        assertThat(properties.get("id")).isInstanceOf(Map.class);
        assertThat(TestJson.string(TestJson.get(properties.get("id"), "format"))).isEqualTo("uuid");
        assertThat(TestJson.get(properties.get("mobile"), "maxLength").toString()).isEqualTo("32");
        assertThat(TestJson.string(TestJson.get(properties.get("mobile"), "pattern"))).isEqualTo("^1[0-9]{10}$");
        assertThat(TestJson.string(TestJson.get(properties.get("total_amount"), "type"))).isEqualTo("number");
        assertThat(TestJson.string(TestJson.get(properties.get("label"), "pattern")))
                .isEqualTo(GeneratorFixture.LABEL_PATTERN);
        List<Object> required = TestJson.array(TestJson.get(document, "components", "schemas", "Customer", "required"));
        assertThat(required).extracting(Object::toString).containsExactly("id", "mobile");
    }

    @Test
    void markupAndQuotesAreNotHtmlEscapedButAreJsonEscaped() {
        String content = generator.generate(fixture.input("GET /customers/{id}"), Format.OPENAPI).content();

        // JSON escaping stays: quote is \" and backslash is \\. Thymeleaf must not turn < into &lt;.
        assertThat(content).contains("\"^[\\\"<&]+$\"");
        assertThat(content).doesNotContain("&lt;").doesNotContain("&amp;");
    }

    @Test
    void unparsableTargetNameFallsBackToPost() {
        Object document = TestJson.parse(generator.generate(fixture.input("customers"), Format.OPENAPI).content());

        assertThat(TestJson.get(document, "paths", "/customers", "post")).isInstanceOf(Map.class);
    }

    @Test
    void propertiesAreSortedForStableOutput() {
        String left = generator.generate(fixture.input("GET /customers/{id}"), Format.OPENAPI).content();
        String right = generator.generate(fixture.input("GET /customers/{id}"), Format.OPENAPI).content();
        List<String> names = new ArrayList<>(List.of("id", "label", "mobile", "total_amount"));

        int previous = -1;
        for (String name : names) {
            int index = left.indexOf("\"" + name + "\":");
            assertThat(index).isGreaterThan(previous);
            previous = index;
        }
        assertThat(left).isEqualTo(right);
    }
}
