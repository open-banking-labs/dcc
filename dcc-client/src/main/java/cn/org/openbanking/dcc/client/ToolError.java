package cn.org.openbanking.dcc.client;

import java.util.Map;

/** Structured MCP tool error; REST adds traceId through ErrorResponse. */
public record ToolError(String code, String message, Map<String, Object> details) {
}
