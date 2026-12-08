package cn.org.openbanking.dcc.client;

import java.util.Map;

/** Uniform error body from contracts/error-codes.md. */
public record ErrorResponse(String code, String message, Map<String, Object> details, String traceId) {
}
