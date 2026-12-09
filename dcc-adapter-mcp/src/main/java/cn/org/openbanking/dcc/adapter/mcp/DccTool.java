package cn.org.openbanking.dcc.adapter.mcp;

import java.util.Map;

/**
 * One MCP tool. Add a {@code @Component} implementing this interface to publish a new tool;
 * {@link McpToolRegistry} discovers every bean and registers it with the MCP server.
 */
public interface DccTool {

    /** MCP tool name, unique across the server. */
    String name();

    /** Human-facing title from contracts/mcp-tools.md. */
    String title();

    /** Prompt-quality description: when to use, when not to use, an example, error codes. */
    String description();

    /** JSON Schema (draft 2020-12) object describing the tool arguments. */
    String inputSchema();

    /** Invoke the tool with already-parsed JSON arguments; failures return {@code {code, message}}. */
    Object call(Map<String, Object> arguments);
}
