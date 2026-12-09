package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.shared.DataType;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/** T-01 · GenerationInput carries the frozen entity, its projection and the referenced dictionaries. */
class GenerationInputTest {

    private final GeneratorFixture fixture = new GeneratorFixture();

    @Test
    void exposesEntityMappingAndDictionaries() {
        GenerationInput input = fixture.input("customer");

        assertThat(input.entity()).isSameAs(fixture.entity);
        assertThat(input.materialization().entityCode()).isEqualTo(GeneratorFixture.ENTITY);
        assertThat(input.dictionaries()).containsKey(GeneratorFixture.MOBILE_DICTIONARY);
        assertThat(input.materialization().applicationCode()).isEqualTo(GeneratorFixture.APPLICATION);
    }

    @Test
    void resolvesDictionaryItemsByCode() {
        GenerationInput input = fixture.input("customer");

        Optional<DictionaryItem> mobile = input.dictionary(GeneratorFixture.MOBILE_DICTIONARY);
        assertThat(mobile).isPresent();
        assertThat(mobile.orElseThrow().dataType()).isEqualTo(DataType.STRING);
        assertThat(input.dictionary("phone.mobile")).isEqualTo(mobile);
    }

    @Test
    void resolvesFieldsInEntityOrderWithTargetConstraints() {
        GenerationInput input = fixture.input("customer");

        assertThat(input.fields()).extracting(ArtifactField::targetField)
                .containsExactly("id", "mobile", "total_amount", "label");
        ArtifactField amount = input.fields().get(2);
        assertThat(amount.dataType()).isEqualTo(DataType.DECIMAL);
        assertThat(amount.precision()).isEqualTo(18);
        assertThat(amount.scale()).isEqualTo(2);
        assertThat(amount.sqlType()).isEqualTo("numeric(18,2)");
        assertThat(amount.nullable()).isTrue();
        assertThat(input.fields().get(0).identity()).isTrue();
        assertThat(input.fields().get(0).nullable()).isFalse();
    }

    @Test
    void modelRefUsesEntityContentHash() {
        GenerationInput input = fixture.input("customer");

        assertThat(input.modelRef()).isEqualTo("customer@sha256:" + fixture.entity.contentHash());
        assertThat(input.modelHeader()).isEqualTo("model@sha256:" + fixture.entity.contentHash());
        assertThat(input.entityRef()).isEqualTo("customer@1.2.0");
    }
}
