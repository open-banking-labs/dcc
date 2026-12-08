package cn.org.openbanking.dcc.domain.catalog;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class ConceptTest {

    private final InMemoryConceptCatalog catalog = new InMemoryConceptCatalog();

    @Test
    void s01_createsConceptInDraftAndRejectsDuplicateCode() {
        Concept concept = newConcept(new Code("customer"), List.of());
        assertThat(concept.status()).isEqualTo(LifecycleStatus.DRAFT);
        catalog.add(concept);

        DomainException error = catchThrowableOfType(
                () -> newConcept(new Code("customer"), List.of()), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.CODE_DUPLICATE);
    }

    @Test
    void s02_rejectsDuplicateAliasCaseInsensitive() {
        Concept first = newConcept(new Code("customer"), List.of("Client"));
        catalog.add(first);
        assertThat(first.aliases()).containsExactly("client");

        DomainException error = catchThrowableOfType(
                () -> newConcept(new Code("party"), List.of("client")), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.CODE_DUPLICATE);
        assertThat(error).hasMessageContaining("client");
    }

    @Test
    void s02_acceptsDistinctAliasesAndKeepsAggregateImmutable() {
        Concept first = newConcept(new Code("customer"), List.of("Client"));
        Concept second = newConcept(new Code("party"), List.of("counterparty"));
        catalog.add(first);
        catalog.add(second);

        assertThat(first.aliases()).containsExactly("client");
        assertThat(second.aliases()).containsExactly("counterparty");
        assertThat(first.status()).isEqualTo(LifecycleStatus.DRAFT);
        assertThat(first.activate()).isNotSameAs(first);
        assertThat(first.status()).isEqualTo(LifecycleStatus.DRAFT);
    }

    private Concept newConcept(Code code, List<String> aliases) {
        return Concept.create(UUID.randomUUID(), code, "客户", "一句话定义", aliases, "crm",
                "alice", Sensitivity.INTERNAL, catalog);
    }
}
