package cn.org.openbanking.dcc.adapter.mcp;

import java.util.function.Function;

/**
 * One read-only MCP resource. The URI contains variables (for example
 * {@code meta://entity/{code}@{version}}), so it is published as a Resource Template and the
 * reader receives the concrete URI from {@code resources/read}.
 */
public record DccResource(String uriTemplate, String name, String title, String description,
                          Function<String, String> reader) {
}
