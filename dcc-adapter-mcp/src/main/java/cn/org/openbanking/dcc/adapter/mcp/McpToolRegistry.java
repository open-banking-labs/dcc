package cn.org.openbanking.dcc.adapter.mcp;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.function.FunctionToolCallback;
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
 * Collects every {@link DccTool} bean and exposes them as one Spring AI
 * {@link ToolCallbackProvider}, which the MCP server auto-configuration turns into
 * {@code tools/list} entries and an MCP {@code tools/call} handler.
 *
 * <p>Adding a tool means adding a bean; this class never needs to change. Duplicate names fail
 * application startup instead of silently shadowing one another.
 */
@Component
public final class McpToolRegistry {

    private final List<DccTool> tools;
    private final Map<String, DccTool> byName;
    private final ToolCallbackProvider provider;

    public McpToolRegistry(List<DccTool> tools) {
        List<DccTool> ordered = new ArrayList<>(tools);
        ordered.sort(Comparator.comparing(DccTool::name));

        Map<String, DccTool> index = new LinkedHashMap<>();
        List<ToolCallback> callbacks = new ArrayList<>(ordered.size());
        for (DccTool tool : ordered) {
            validate(tool);
            if (index.putIfAbsent(tool.name(), tool) != null) {
                throw new IllegalStateException("Duplicate MCP tool name: " + tool.name());
            }
            callbacks.add(callback(tool));
        }

        this.tools = List.copyOf(ordered);
        this.byName = Collections.unmodifiableMap(index);
        this.provider = ToolCallbackProvider.from(callbacks);
    }

    /** Registered tools in name order. */
    public List<DccTool> tools() {
        return tools;
    }

    /** Look up a tool by MCP name; used by contract tests. */
    public Optional<DccTool> find(String name) {
        return Optional.ofNullable(byName.get(name));
    }

    /** The single provider handed to Spring AI's MCP server auto-configuration. */
    public ToolCallbackProvider provider() {
        return provider;
    }

    @Bean
    public ToolCallbackProvider dccToolCallbackProvider() {
        return provider;
    }

    private static ToolCallback callback(DccTool tool) {
        return FunctionToolCallback
                .builder(tool.name(), (Map<String, Object> arguments, ToolContext context) ->
                        tool.call(arguments == null ? Map.of() : arguments))
                .description(tool.description())
                .inputSchema(tool.inputSchema())
                .inputType(Map.class)
                .build();
    }

    private static void validate(DccTool tool) {
        if (tool == null) {
            throw new IllegalStateException("DccTool must not be null");
        }
        if (!StringUtils.hasText(tool.name())) {
            throw new IllegalStateException("DccTool name is required: " + tool.getClass().getName());
        }
        if (!StringUtils.hasText(tool.title())) {
            throw new IllegalStateException("DccTool title is required: " + tool.name());
        }
        if (!StringUtils.hasText(tool.description())) {
            throw new IllegalStateException("DccTool description is required: " + tool.name());
        }
        if (!StringUtils.hasText(tool.inputSchema())) {
            throw new IllegalStateException("DccTool inputSchema is required: " + tool.name());
        }
    }
}
