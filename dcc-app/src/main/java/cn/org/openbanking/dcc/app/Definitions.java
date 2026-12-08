package cn.org.openbanking.dcc.app;

import cn.org.openbanking.dcc.domain.catalog.Concept;
import cn.org.openbanking.dcc.domain.catalog.ConceptCatalog;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryCatalog;
import cn.org.openbanking.dcc.domain.catalog.EnumValue;
import cn.org.openbanking.dcc.domain.model.FieldTypeAmbiguousException;
import cn.org.openbanking.dcc.domain.model.FieldDictionaryMissingException;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.model.ModelReferences;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Parses the protocol-neutral Map payloads into domain aggregates. Shared by validate and apply so
 * that a candidate can never be checked with different rules than the one that is written.
 */
public final class Definitions {

    private Definitions() {
    }

    public static Concept concept(Map<String, Object> payload, UUID id, ConceptCatalog catalog) {
        return Concept.create(id, code(payload, "code"), requiredText(payload, "name"),
                text(payload, "definition", requiredText(payload, "name")), strings(payload.get("aliases")),
                text(payload, "domainCode", null), text(payload, "owner", "agent"),
                enumValue(Sensitivity.class, payload, "sensitivity", Sensitivity.INTERNAL, "sensitivity"), catalog);
    }

    public static Concept extendConcept(Map<String, Object> payload, Concept existing, ConceptCatalog catalog) {
        return Concept.restore(existing.id(), existing.code(),
                text(payload, "name", existing.name()), text(payload, "definition", existing.definition()),
                payload.containsKey("aliases") ? strings(payload.get("aliases")) : existing.aliases(),
                payload.containsKey("domainCode") ? text(payload, "domainCode", null) : existing.domainCode(),
                text(payload, "owner", existing.owner()),
                enumValue(Sensitivity.class, payload, "sensitivity", existing.sensitivity(), "sensitivity"),
                existing.status());
    }

    public static DictionaryItem dictionary(Map<String, Object> payload, UUID id, DictionaryCatalog catalog) {
        return DictionaryItem.create(id, code(payload, "code"), requiredText(payload, "name"),
                enumValue(DataType.class, payload, "dataType", null, "dataType"),
                number(payload, "length"), number(payload, "precision"), number(payload, "scale"),
                flag(payload, "required", false), text(payload, "pattern", null), enumValues(payload.get("enumValues")),
                enumValue(Sensitivity.class, payload, "sensitivity", Sensitivity.INTERNAL, "sensitivity"), catalog);
    }

    public static DictionaryItem extendDictionary(Map<String, Object> payload, DictionaryItem existing,
                                                  DictionaryCatalog catalog) {
        return DictionaryItem.restore(existing.id(), existing.code(),
                text(payload, "name", existing.name()),
                enumValue(DataType.class, payload, "dataType", existing.dataType(), "dataType"),
                value(payload, "length", existing.length()), value(payload, "precision", existing.precision()),
                value(payload, "scale", existing.scale()), flag(payload, "required", existing.required()),
                payload.containsKey("pattern") ? text(payload, "pattern", null) : existing.pattern(),
                payload.containsKey("enumValues") ? enumValues(payload.get("enumValues")) : existing.enumValues(),
                enumValue(Sensitivity.class, payload, "sensitivity", existing.sensitivity(), "sensitivity"),
                existing.status());
    }

    public static LogicalField field(Map<String, Object> payload, ModelReferences references) {
        Code code = code(payload, "code");
        String name = text(payload, "name", code.value());
        boolean required = flag(payload, "required", false);
        boolean identity = flag(payload, "identity", false);
        Sensitivity sensitivity = enumValue(Sensitivity.class, payload, "sensitivity", Sensitivity.INTERNAL,
                "sensitivity");
        String dictionaryCode = text(payload, "dictionaryCode", null);
        String inlineType = text(payload, "inlineType", null);
        Integer length = number(payload, "length");
        Integer precision = number(payload, "precision");
        Integer scale = number(payload, "scale");
        String description = text(payload, "description", null);

        if (dictionaryCode != null) {
            if (inlineType != null) {
                throw new FieldTypeAmbiguousException("Dictionary and inline type are mutually exclusive: "
                        + code.value(), "dictionaryCode/inlineType");
            }
            return LogicalField.dictionary(code, name, new Code(dictionaryCode), required, length, precision, scale,
                    identity, sensitivity, description, references);
        }
        DataType type = enumValue(DataType.class, payload, "inlineType", null, "inlineType");
        String expression = text(payload, "derivedExpression", null);
        if (type == null || expression == null) {
            throw new FieldDictionaryMissingException("Field requires dictionaryCode or inlineType: " + code.value());
        }
        return LogicalField.derived(code, name, type, expression, required, length, precision, scale, sensitivity,
                description);
    }

    public static LogicalEntity entity(Map<String, Object> payload, UUID id, ModelReferences references,
                                       String baseVersion) {
        Code code = code(payload, "code");
        String version = text(payload, "version", baseVersion);
        return LogicalEntity.create(id, code, text(payload, "name", code.value()),
                code(payload, "conceptCode"), text(payload, "description", null),
                SemVer.parse(version == null ? "1.0.0" : version), optionalCode(payload, "extendsCode"),
                asList(payload.get("fields")).stream()
                        .map(value -> field(asMap(value), references))
                        .toList(),
                references);
    }

    public static String requiredText(Map<String, Object> payload, String key) {
        String value = text(payload, key, null);
        if (value == null) {
            throw new ValidationFailedException(key + " is required", key);
        }
        return value;
    }

    public static String text(Map<String, Object> payload, String key, String fallback) {
        Object value = payload.get(key);
        if (value == null) {
            return fallback;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? fallback : text;
    }

    public static Code code(Map<String, Object> payload, String key) {
        return new Code(requiredText(payload, key));
    }

    public static Code optionalCode(Map<String, Object> payload, String key) {
        String value = text(payload, key, null);
        return value == null ? null : new Code(value);
    }

    public static Map<String, Object> asMap(Object value) {
        if (!(value instanceof Map<?, ?> raw)) {
            throw new ValidationFailedException("Expected an object payload", "payload");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        raw.forEach((key, item) -> result.put(String.valueOf(key), item));
        return result;
    }

    public static List<?> asList(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> list) {
            return list;
        }
        throw new ValidationFailedException("Expected an array payload", "payload");
    }

    private static List<String> strings(Object value) {
        return asList(value).stream().map(item -> {
            if (!(item instanceof String text) || text.isBlank()) {
                throw new ValidationFailedException("Expected a non-blank string", "aliases");
            }
            return text.trim();
        }).toList();
    }

    private static List<EnumValue> enumValues(Object value) {
        return asList(value).stream().map(item -> {
            Map<String, Object> map = asMap(item);
            return new EnumValue(requiredText(map, "code"), requiredText(map, "label"));
        }).toList();
    }

    private static boolean flag(Map<String, Object> payload, String key, boolean fallback) {
        Object value = payload.get(key);
        if (value == null) {
            return fallback;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        String text = String.valueOf(value).trim().toLowerCase(Locale.ROOT);
        if (text.equals("true") || text.equals("false")) {
            return Boolean.parseBoolean(text);
        }
        throw new ValidationFailedException(key + " must be a boolean", key);
    }

    private static Integer number(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        if (value == null) {
            return null;
        }
        try {
            if (value instanceof Number number) {
                return number.intValue();
            }
            return Integer.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            throw new ValidationFailedException(key + " must be an integer", key);
        }
    }

    private static Integer value(Map<String, Object> payload, String key, Integer fallback) {
        return payload.containsKey(key) ? number(payload, key) : fallback;
    }

    private static <T extends Enum<T>> T enumValue(Class<T> type, Map<String, Object> payload, String key,
                                                   T fallback, String path) {
        Object value = payload.get(key);
        if (value == null) {
            return fallback;
        }
        String name = String.valueOf(value).trim().toUpperCase(Locale.ROOT);
        if (name.isEmpty()) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException e) {
            throw new ValidationFailedException(key + " is invalid: " + value, path);
        }
    }
}
