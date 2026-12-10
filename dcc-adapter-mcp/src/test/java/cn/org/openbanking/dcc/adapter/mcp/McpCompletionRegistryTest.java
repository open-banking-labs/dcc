package cn.org.openbanking.dcc.adapter.mcp;

import io.modelcontextprotocol.spec.McpSchema.CompleteResult;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Completion candidates follow the contract: prefix filter, code order, empty on no match, cap 100. */
class McpCompletionRegistryTest {

    @Test
    void filtersByPrefixAndSortsByCode() {
        CompleteResult result = McpCompletionRegistry.complete("cust",
                List.of("customer.b", "account", "customer.a", "Customer.c"));

        assertThat(result.completion().values())
                .containsExactly("Customer.c", "customer.a", "customer.b");
        assertThat(result.completion().total()).isEqualTo(3);
        assertThat(result.completion().hasMore()).isFalse();
    }

    @Test
    void emptyPrefixReturnsEveryCandidateInCodeOrder() {
        CompleteResult result = McpCompletionRegistry.complete("",
                List.of("phone.mobile", "account", "phone.work"));

        assertThat(result.completion().values()).containsExactly("account", "phone.mobile", "phone.work");
    }

    @Test
    void noMatchIsAnEmptyListNotEmptyAnError() {
        CompleteResult result = McpCompletionRegistry.complete("zzz",
                List.of("phone.mobile", "account"));

        assertThat(result.completion().values()).isEmpty();
        assertThat(result.completion().total()).isZero();
        assertThat(result.completion().hasMore()).isFalse();
    }

    @Test
    void capsAtOneHundredCandidatesAndReportsMore() {
        List<String> candidates = new ArrayList<>();
        for (int index = 0; index < 150; index++) {
            candidates.add("entity." + String.format("%03d", index));
        }

        CompleteResult result = McpCompletionRegistry.complete("entity.", candidates);

        assertThat(result.completion().values()).hasSize(100).startsWith("entity.000").endsWith("entity.099");
        assertThat(result.completion().total()).isEqualTo(150);
        assertThat(result.completion().hasMore()).isTrue();
    }
}
