package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Validate command shared by REST and MCP. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ValidateRequest(String kind, Object payload, String baseVersion) {
}
