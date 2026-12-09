package cn.org.openbanking.dcc.adapter.mcp;

import cn.org.openbanking.dcc.client.FieldMappingRequest;
import cn.org.openbanking.dcc.client.OmittedFieldRequest;
import cn.org.openbanking.dcc.client.ToolError;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Shared argument parsing and error mapping for {@link DccTool} implementations.
 *
 * <p>The MCP SDK hands tools a raw {@code Map<String, Object>} instead of typed method
 * arguments, so parsing lives here: missing or malformed arguments become the same
 * {@code VALIDATION_FAILED} structure the annotated tools returned.
 */
final class DccToolSupport {

    private DccToolSupport() {
    }

    static Object call(Supplier<Object> action) {
        try {
            return action.get();
        } catch (DomainException error) {
            return new ToolError(error.code(), error.getMessage(), error.details());
        } catch (IllegalArgumentException error) {
            return new ToolError("VALIDATION_FAILED", error.getMessage(),
                    Map.of("message", error.getMessage() == null ? "" : error.getMessage()));
        }
    }

    static String requiredString(Map<String, Object> arguments, String name) {
        String value = optionalString(arguments, name);
        if (value == null || value.isBlank()) {
            throw new ValidationFailedException(name + " is required", name);
        }
        return value;
    }

    static String optionalString(Map<String, Object> arguments, String name) {
        Object value = value(arguments, name);
        return value == null ? null : String.valueOf(value);
    }

    static List<String> stringList(Map<String, Object> arguments, String name) {
        Object value = value(arguments, name);
        if (value == null) {
            return null;
        }
        if (value instanceof List<?> items) {
            List<String> out = new ArrayList<>();
            for (Object item : items) {
                if (item == null) {
                    throw new ValidationFailedException(name + " must not contain null", name);
                }
                out.add(String.valueOf(item));
            }
            return out;
        }
        return List.of(String.valueOf(value));
    }

    static Integer integer(Map<String, Object> arguments, String name, Integer defaultValue) {
        Object value = value(arguments, name);
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException error) {
            throw new ValidationFailedException(name + " must be an integer: " + value, name);
        }
    }

    static Boolean optionalBoolean(Map<String, Object> arguments, String name) {
        Object value = value(arguments, name);
        if (value == null) {
            return null;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        return Boolean.valueOf(String.valueOf(value));
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> requiredMap(Map<String, Object> arguments, String name) {
        Object value = value(arguments, name);
        if (value == null) {
            throw new ValidationFailedException(name + " is required", name);
        }
        if (value instanceof Map<?, ?> map) {
            return (Map<String, Object>) map;
        }
        throw new ValidationFailedException(name + " must be an object", name);
    }

    static List<Map<String, Object>> mapList(Map<String, Object> arguments, String name) {
        Object value = value(arguments, name);
        if (value == null) {
            return null;
        }
        if (!(value instanceof List<?> items)) {
            throw new ValidationFailedException(name + " must be an array of objects", name);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object item : items) {
            if (!(item instanceof Map<?, ?> map)) {
                throw new ValidationFailedException(name + " must be an array of objects", name);
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> typed = (Map<String, Object>) map;
            out.add(typed);
        }
        return out;
    }

    static List<FieldMappingRequest> mappings(List<Map<String, Object>> raw) {
        if (raw == null) {
            return List.of();
        }
        List<FieldMappingRequest> out = new ArrayList<>();
        for (Map<String, Object> item : raw) {
            out.add(new FieldMappingRequest(text(item, "fieldCode"), text(item, "targetField"),
                    number(item, "length"), number(item, "precision"), number(item, "scale"),
                    text(item, "masking"), bool(item, "nullable")));
        }
        return out;
    }

    static List<OmittedFieldRequest> omissions(List<Map<String, Object>> raw) {
        if (raw == null) {
            return List.of();
        }
        List<OmittedFieldRequest> out = new ArrayList<>();
        for (Map<String, Object> item : raw) {
            out.add(new OmittedFieldRequest(text(item, "fieldCode"), text(item, "reason")));
        }
        return out;
    }

    private static Object value(Map<String, Object> arguments, String name) {
        return arguments == null ? null : arguments.get(name);
    }

    private static String text(Map<String, Object> item, String key) {
        Object value = item.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private static Integer number(Map<String, Object> item, String key) {
        Object value = item.get(key);
        return value instanceof Number n ? n.intValue() : value == null ? null : Integer.valueOf(String.valueOf(value));
    }

    private static Boolean bool(Map<String, Object> item, String key) {
        Object value = item.get(key);
        return value instanceof Boolean b ? b : value == null ? null : Boolean.valueOf(String.valueOf(value));
    }
}
