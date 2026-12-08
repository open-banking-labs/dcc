package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Apply command shared by REST and MCP; the payload is one of the definition request records. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApplyRequest(String kind, Object payload, String mode, String message) {
}
