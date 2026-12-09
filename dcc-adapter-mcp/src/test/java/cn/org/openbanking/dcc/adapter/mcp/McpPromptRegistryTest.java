package cn.org.openbanking.dcc.adapter.mcp;

import io.modelcontextprotocol.server.McpServerFeatures.SyncPromptSpecification;
import io.modelcontextprotocol.server.McpSyncServerExchange;
import io.modelcontextprotocol.spec.McpSchema.GetPromptRequest;
import io.modelcontextprotocol.spec.McpSchema.GetPromptResult;
import io.modelcontextprotocol.spec.McpSchema.PromptMessage;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Both contract prompts are registered and render a non-empty user message. */
class McpPromptRegistryTest {

    private final McpPromptRegistry registry = new McpPromptRegistry(
            List.of(new GenerateTablePrompt(), new ReviewChangePrompt()));

    @Test
    void bothContractPromptsAreRegisteredWithArguments() {
        assertThat(registry.prompts()).extracting(DccPrompt::name)
                .containsExactly("generate-table", "review-change");
        assertThat(registry.find("generate-table").orElseThrow().arguments())
                .extracting(argument -> argument.name())
                .containsExactly("entityCode", "entityVersion", "applicationCode", "targetName", "dialect");
        assertThat(registry.find("review-change").orElseThrow().arguments())
                .extracting(argument -> argument.name())
                .containsExactly("changeRequestId", "applicationCode");
    }

    @Test
    void generateTablePromptRequiresValidationBeforeGeneration() {
        DccPrompt prompt = registry.find("generate-table").orElseThrow();

        GetPromptResult result = prompt.get(Map.of(
                "entityCode", "customer", "entityVersion", "1.2.0",
                "applicationCode", "crm", "targetName", "customer"));

        String text = text(result);
        assertThat(text).contains("validate").contains("map").contains("generate")
                .contains("customer@1.2.0").contains("不得跳步");
        assertThat(result.description()).isNotBlank();
    }

    @Test
    void reviewChangePromptFocusesOnBreakingChangesAndReferences() {
        DccPrompt prompt = registry.find("review-change").orElseThrow();

        String text = text(prompt.get(Map.of("changeRequestId", "cr-42")));

        assertThat(text).contains("cr-42").contains("BREAKING").contains("impact")
                .contains("APPROVE").contains("REQUEST_CHANGES");
    }

    @Test
    void missingRequiredPromptArgumentIsInvalidParams() {
        DccPrompt prompt = registry.find("generate-table").orElseThrow();

        assertThatThrownBy(() -> prompt.get(Map.of("entityCode", "customer")))
                .isInstanceOf(io.modelcontextprotocol.spec.McpError.class)
                .hasMessageContaining("entityVersion is required");
    }

    @Test
    void specificationsCarryThePromptAndHandler() {
        List<SyncPromptSpecification> specifications = registry.dccPromptSpecifications();

        assertThat(specifications).extracting(specification -> specification.prompt().name())
                .containsExactly("generate-table", "review-change");
        SyncPromptSpecification generate = specifications.get(0);
        GetPromptResult result = generate.promptHandler().apply(
                org.mockito.Mockito.mock(McpSyncServerExchange.class),
                new GetPromptRequest("generate-table", Map.of("entityCode", "customer",
                        "entityVersion", "1.0.0", "applicationCode", "crm", "targetName", "customer")));
        assertThat(result.messages()).hasSize(1);
    }

    private static String text(GetPromptResult result) {
        assertThat(result.messages()).isNotEmpty();
        PromptMessage message = result.messages().get(0);
        assertThat(message.content()).isInstanceOf(TextContent.class);
        return ((TextContent) message.content()).text();
    }
}
