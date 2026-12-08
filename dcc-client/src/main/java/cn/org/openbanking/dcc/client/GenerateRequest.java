package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

/** POST /api/v1/generate and MCP generate request. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record GenerateRequest(String entityCode, String entityVersion, String applicationCode, String targetKind,
                              String targetName, String format) {
}
