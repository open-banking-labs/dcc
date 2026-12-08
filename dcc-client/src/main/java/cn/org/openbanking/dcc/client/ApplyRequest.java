package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Apply command shared by REST and MCP; the payload is one of the definition request records. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApplyRequest(String kind, Object payload, String mode, String message) {

    /**
     * REST writes carry mode/message in the body, either next to the definition fields or next to
     * an MCP-style nested payload. This is pure wire mapping; the defaults match the old query params.
     */
    public static ApplyRequest fromBody(String kind, Map<String, Object> body) {
        Map<String, Object> source = body == null ? Map.of() : body;
        Map<String, Object> payload = new LinkedHashMap<>();
        if (source.get("payload") instanceof Map<?, ?> nested) {
            nested.forEach((key, value) -> payload.put(String.valueOf(key), value));
        } else {
            payload.putAll(source);
        }
        payload.remove("mode");
        payload.remove("message");
        payload.remove("payload");
        String mode = text(source, "mode", "CREATE");
        String message = text(source, "message", "api: create " + kind.toLowerCase(Locale.ROOT));
        return new ApplyRequest(kind, payload, mode, message);
    }

    private static String text(Map<String, Object> source, String key, String fallback) {
        Object value = source.get(key);
        return value instanceof String text && !text.isBlank() ? text : fallback;
    }
}
