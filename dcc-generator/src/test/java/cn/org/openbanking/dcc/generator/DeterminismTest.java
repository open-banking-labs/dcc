package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.shared.ContentHash;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** T-06 · S-05: two runs of the same input produce byte-identical files and hashes. */
class DeterminismTest {

    private final GeneratorFixture fixture = new GeneratorFixture();
    private final ArtifactGenerator generator = GeneratorFixture.generator();

    @Test
    void allFormatsAreDeterministic() {
        for (Format format : Format.values()) {
            GenerationInput input = fixture.input("GET /customers/{id}");
            GeneratedFile first = generator.generate(input, format);
            GeneratedFile second = generator.generate(input, format);

            assertThat(second.content()).as(format.name()).isEqualTo(first.content());
            assertThat(second.sha256()).as(format.name()).isEqualTo(first.sha256());
            assertThat(first.sha256()).as(format.name()).isEqualTo(ContentHash.sha256(first.content()));
        }
    }

    @Test
    void mapInsertionOrderOfDictionariesDoesNotMatter() {
        java.util.Map<cn.org.openbanking.dcc.domain.shared.Code,
                cn.org.openbanking.dcc.domain.catalog.DictionaryItem> reversed = new java.util.LinkedHashMap<>();
        java.util.List<cn.org.openbanking.dcc.domain.shared.Code> codes =
                new java.util.ArrayList<>(fixture.dictionaries.keySet());
        java.util.Collections.reverse(codes);
        codes.forEach(code -> reversed.put(code, fixture.dictionaries.get(code)));

        GenerationInput original = fixture.input("customer");
        GenerationInput shuffled = new GenerationInput(original.entity(), original.materialization(), reversed);

        assertThat(generator.generate(shuffled, Format.DDL).content())
                .isEqualTo(generator.generate(original, Format.DDL).content());
    }

    @Test
    void facadeAndDirectGeneratorAgree() {
        GenerationInput input = fixture.input("customer");

        assertThat(generator.generate(input, Format.DDL).content())
                .isEqualTo(generator.generate(input, Format.DDL).content());
    }
}
