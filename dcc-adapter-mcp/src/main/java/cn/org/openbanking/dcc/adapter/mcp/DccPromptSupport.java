package cn.org.openbanking.dcc.adapter.mcp;

import io.modelcontextprotocol.spec.McpError;
import io.modelcontextprotocol.spec.McpSchema;
import io.modelcontextprotocol.spec.McpSchema.PromptArgument;

import java.util.Map;

/** Argument parsing shared by prompt implementations. */
final class DccPromptSupport {

    private DccPromptSupport() {
    }

    static PromptArgument argument(String name, String title, String description, boolean required) {
        return PromptArgument.builder(name)
                .title(title)
                .description(description)
                .required(required)
                .build();
    }

    static String required(Map<String, Object> arguments, String name) {
        Object value = arguments == null ? null : arguments.get(name);
        if (value == null || String.valueOf(value).isBlank()) {
            throw McpError.builder(McpSchema.ErrorCodes.INVALID_PARAMS)
                    .message(name + " is required")
                    .data(Map.of("argument", name))
                    .build();
        }
        return String.valueOf(value).trim();
    }

    static String optional(Map<String, Object> arguments, String name, String fallback) {
        Object value = arguments == null ? null : arguments.get(name);
        if (value == null || String.valueOf(value).isBlank()) {
            return fallback;
        }
        return String.valueOf(value).trim();
    }
}
