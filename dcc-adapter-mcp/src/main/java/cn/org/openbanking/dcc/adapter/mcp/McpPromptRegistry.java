package cn.org.openbanking.dcc.adapter.mcp;

import io.modelcontextprotocol.server.McpServerFeatures.SyncPromptSpecification;
import io.modelcontextprotocol.spec.McpSchema.Prompt;
import io.modelcontextprotocol.spec.McpSchema.PromptArgument;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Collects every {@link DccPrompt} bean and exposes the Spring AI 2.1 prompt specifications the
 * MCP server auto-configuration turns into {@code prompts/list} and {@code prompts/get}.
 *
 * <p>Adding a prompt means adding a bean; duplicate names fail application startup.
 */
@Component
public final class McpPromptRegistry {

    private final List<DccPrompt> prompts;
    private final Map<String, DccPrompt> byName;

    public McpPromptRegistry(List<DccPrompt> prompts) {
        List<DccPrompt> ordered = new ArrayList<>(prompts);
        ordered.sort(Comparator.comparing(DccPrompt::name));

        Map<String, DccPrompt> index = new LinkedHashMap<>();
        for (DccPrompt prompt : ordered) {
            validate(prompt);
            if (index.putIfAbsent(prompt.name(), prompt) != null) {
                throw new IllegalStateException("Duplicate MCP prompt name: " + prompt.name());
            }
        }
        this.prompts = List.copyOf(ordered);
        this.byName = Collections.unmodifiableMap(index);
    }

    /** Registered prompts in name order; used by tests. */
    public List<DccPrompt> prompts() {
        return prompts;
    }

    /** Look up a prompt by MCP name; used by tests. */
    public Optional<DccPrompt> find(String name) {
        return Optional.ofNullable(byName.get(name));
    }

    /** Spring AI 2.1 collects these beans into the MCP server's prompt list. */
    @Bean
    public List<SyncPromptSpecification> dccPromptSpecifications() {
        return prompts.stream().map(McpPromptRegistry::specification).toList();
    }

    private static SyncPromptSpecification specification(DccPrompt prompt) {
        List<PromptArgument> arguments = prompt.arguments() == null ? List.of() : prompt.arguments();
        Prompt definition = Prompt.builder(prompt.name())
                .title(prompt.title())
                .description(prompt.description())
                .arguments(arguments)
                .build();
        return new SyncPromptSpecification(definition, (exchange, request) -> prompt.get(
                request.arguments() == null ? Map.of() : request.arguments()));
    }

    private static void validate(DccPrompt prompt) {
        if (prompt == null) {
            throw new IllegalStateException("DccPrompt must not be null");
        }
        if (!StringUtils.hasText(prompt.name())) {
            throw new IllegalStateException("DccPrompt name is required: " + prompt.getClass().getName());
        }
        if (!StringUtils.hasText(prompt.title())) {
            throw new IllegalStateException("DccPrompt title is required: " + prompt.name());
        }
        if (!StringUtils.hasText(prompt.description())) {
            throw new IllegalStateException("DccPrompt description is required: " + prompt.name());
        }
        if (prompt.arguments() != null) {
            for (PromptArgument argument : prompt.arguments()) {
                if (argument == null || !StringUtils.hasText(argument.name())) {
                    throw new IllegalStateException("DccPrompt argument name is required: " + prompt.name());
                }
            }
        }
    }
}
