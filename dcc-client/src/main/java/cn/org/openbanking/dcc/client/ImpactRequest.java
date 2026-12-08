package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

/** GET /api/v1/impact and MCP impact request. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ImpactRequest(String kind, String code, String change) {
}
