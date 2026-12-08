package cn.org.openbanking.dcc.domain.catalog;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class DictionaryItemTest {

    private final InMemoryDictionaryCatalog catalog = new InMemoryDictionaryCatalog();

    @Test
    void s03_rejectsEnumWithoutValues() {
        DomainException error = catchThrowableOfType(
                () -> newItem(new Code("customer.type"), DataType.ENUM, null, null, null, List.of()),
                DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.DICTIONARY_TYPE_INVALID);
        assertThat(error.details().get("dataType")).isEqualTo("ENUM");
    }

    @Test
    void s03_rejectsStringWithScale() {
        DomainException error = catchThrowableOfType(
                () -> newItem(new Code("customer.name"), DataType.STRING, 32, null, 2, null),
                DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.DICTIONARY_TYPE_INVALID);
        assertThat(error.details().get("violation")).isEqualTo("precision/scale");
    }

    @Test
    void s03_acceptsMatchingTypeConstraints() {
        DictionaryItem stringItem = newItem(new Code("customer.name"), DataType.STRING, 32, null, null, null);
        DictionaryItem enumItem = newItem(new Code("customer.type"), DataType.ENUM, null, null, null,
                List.of(new EnumValue("vip", "VIP")));

        assertThat(stringItem.status()).isEqualTo(LifecycleStatus.DRAFT);
        assertThat(enumItem.enumValues()).extracting(EnumValue::code).containsExactly("vip");
    }

    @Test
    void s09_rejectsDeprecateWhenReferenced() {
        DictionaryItem item = newItem(new Code("phone.mobile"), DataType.STRING, 32, null, null, null);
        catalog.add(item);
        Reference reference = new Reference(ReferenceKind.ENTITY, "customer", "mobile");
        catalog.addReferences(item.code(), List.of(reference));
        DictionaryItem active = item.activate();

        DomainException error = catchThrowableOfType(() -> active.deprecate(catalog), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.DICTIONARY_REFERENCED);
        assertThat(error.details().get("references")).isEqualTo(List.of(reference));
        assertThat(active.status()).isEqualTo(LifecycleStatus.ACTIVE);
    }

    @Test
    void s09_unreferencedItemCanBeDeprecated() {
        DictionaryItem item = newItem(new Code("phone.fax"), DataType.STRING, 16, null, null, null);
        catalog.add(item);

        assertThat(item.activate().deprecate(catalog).status()).isEqualTo(LifecycleStatus.DEPRECATED);
    }

    private DictionaryItem newItem(Code code, DataType dataType, Integer length, Integer precision,
                                   Integer scale, List<EnumValue> values) {
        return DictionaryItem.create(UUID.randomUUID(), code, "字典项", dataType, length, precision, scale,
                false, null, values, Sensitivity.INTERNAL, catalog);
    }
}
