package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/** GET /api/v1/search and MCP search request. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record SearchRequest(String query, List<String> kinds, Integer limit) {
}
