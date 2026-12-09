package cn.org.openbanking.dcc.adapter.mcp;

import io.modelcontextprotocol.spec.McpSchema;

import java.util.List;
import java.util.Map;

/** One MCP prompt. The prompt only renders instructions; it never writes metadata by itself. */
public interface DccPrompt {

    /** MCP prompt name, unique across the server. */
    String name();

    /** Human-facing title from contracts/mcp-tools.md. */
    String title();

    /** What the prompt is for and which tools it drives. */
    String description();

    /** Arguments exposed by {@code prompts/list}; required arguments are enforced by the handler. */
    List<McpSchema.PromptArgument> arguments();

    /** Render the prompt for one {@code prompts/get} request. */
    McpSchema.GetPromptResult get(Map<String, Object> arguments);
}
