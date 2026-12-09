package cn.org.openbanking.dcc.domain.governance;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;

/** L5 quality rule bound to an entity or field. Immutable. */
public final class QualityRule {

    private final UUID id;
    private final Code code;
    private final RuleScope scope;
    private final Code target;
    private final RuleType type;
    private final RuleSeverity severity;
    private final Map<String, Object> params;

    private QualityRule(UUID id, Code code, RuleScope scope, Code target, RuleType type, RuleSeverity severity,
                        Map<String, Object> params) {
        this.id = Objects.requireNonNull(id, "id");
        this.code = Objects.requireNonNull(code, "code");
        this.scope = Objects.requireNonNull(scope, "scope");
        this.target = Objects.requireNonNull(target, "target");
        this.type = Objects.requireNonNull(type, "type");
        this.severity = Objects.requireNonNull(severity, "severity");
        this.params = Collections.unmodifiableMap(new TreeMap<>(params));
    }

    public static QualityRule create(UUID id, RuleScope scope, Code target, RuleType type, RuleSeverity severity,
                                     Map<String, Object> params) {
        Code derived = new Code(scope.name().toLowerCase() + "." + target.value() + "." + type.name().toLowerCase());
        return create(id, derived, scope, target, type, severity, params);
    }

    public static QualityRule create(UUID id, Code code, RuleScope scope, Code target, RuleType type,
                                     RuleSeverity severity, Map<String, Object> params) {
        validateParams(type, params == null ? Map.of() : params);
        return new QualityRule(id, code, scope, target, type, severity, params == null ? Map.of() : params);
    }

    public UUID id() {
        return id;
    }

    public Code code() {
        return code;
    }

    public RuleScope scope() {
        return scope;
    }

    public Code target() {
        return target;
    }

    public RuleType type() {
        return type;
    }

    public RuleSeverity severity() {
        return severity;
    }

    public Map<String, Object> params() {
        return params;
    }

    /** Deterministic, human-readable summary of the parameters. */
    public String expression() {
        List<String> parts = new ArrayList<>();
        new TreeMap<>(params).forEach((key, value) -> parts.add(key + "=" + value));
        return String.join(", ", parts);
    }

    /** First integer parameter found under one of the aliases, else the fallback. */
    public int intParam(int fallback, String... keys) {
        for (String key : keys) {
            Object value = params.get(key);
            if (value instanceof Number number) {
                return number.intValue();
            }
            if (value instanceof String text && !text.isBlank()) {
                return Integer.parseInt(text.trim());
            }
        }
        return fallback;
    }

    private static void validateParams(RuleType type, Map<String, Object> params) {
        switch (type) {
            case LENGTH -> {
                requirePositive(params, "max", "maxLength");
                if (params.containsKey("min")) {
                    requirePositive(params, "min", "minLength");
                }
            }
            case RANGE -> {
                int min = requirePositive(params, "min", "minValue");
                int max = requirePositive(params, "max", "maxValue");
                if (min > max) {
                    throw new ValidationFailedException("Range rule requires min <= max", "params.min");
                }
            }
            case ENUM -> requirePresent(params, "values", "enumValues");
            case PATTERN -> requirePresent(params, "regex", "pattern");
            case MASK_COVERAGE -> requirePresent(params, "masking", "mask");
            case NOT_NULL -> {
                // no parameters required
            }
        }
    }

    private static int requirePositive(Map<String, Object> params, String... keys) {
        for (String key : keys) {
            Object value = params.get(key);
            if (value == null) {
                throw new ValidationFailedException("Rule requires parameter: " + key, "params." + key);
            }
            int parsed;
            if (value instanceof Number number) {
                parsed = number.intValue();
            } else if (value instanceof String text) {
                parsed = Integer.parseInt(text.trim());
            } else {
                throw new ValidationFailedException("Rule parameter is not numeric: " + key, "params." + key);
            }
            if (parsed <= 0) {
                throw new ValidationFailedException("Rule parameter must be positive: " + key, "params." + key);
            }
            return parsed;
        }
        throw new ValidationFailedException("Rule requires parameter: " + keys[0], "params." + keys[0]);
    }

    private static void requirePresent(Map<String, Object> params, String... keys) {
        for (String key : keys) {
            Object value = params.get(key);
            if (value != null && !(value instanceof String text && text.isBlank())) {
                return;
            }
        }
        throw new ValidationFailedException("Rule requires parameter: " + keys[0], "params." + keys[0]);
    }
}
