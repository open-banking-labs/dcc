package cn.org.openbanking.dcc.domain.governance;

import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Evaluates L5 quality rules against an entity. ERROR violations block (throw), WARN ones are returned.
 * This is the single evaluation implementation; dcc-app exposes it as a Spring bean without
 * making the domain depend on any framework.
 */
public class RuleEvaluator {

    public List<RuleViolation> evaluate(LogicalEntity entity, List<QualityRule> rules,
                                        Map<String, DictionaryItem> dictionaries,
                                        Map<String, Masking> masks) {
        List<RuleViolation> violations = new ArrayList<>();
        for (QualityRule rule : rules) {
            for (LogicalField field : entity.fields()) {
                if (!matches(entity, field, rule)) {
                    continue;
                }
                String message = check(rule, field, dictionaries.get(dictionaryCode(field)),
                        masks.get(field.code().value()));
                if (message != null) {
                    violations.add(new RuleViolation(rule.code().value(), field.code().value(),
                            rule.severity().name(), message));
                }
            }
        }

        List<Map<String, Object>> errors = violations.stream()
                .filter(violation -> RuleSeverity.ERROR.name().equals(violation.severity()))
                .map(violation -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("code", violation.code());
                    item.put("field", violation.field());
                    item.put("severity", violation.severity());
                    item.put("message", violation.message());
                    return item;
                })
                .toList();

        if (!errors.isEmpty()) {
            throw new ValidationFailedException("Quality rules violated",
                    Map.of("violations", errors));
        }
        return violations;
    }

    private static boolean matches(LogicalEntity entity, LogicalField field, QualityRule rule) {
        if (rule.scope() == RuleScope.ENTITY) {
            return entity.code().value().equals(rule.target().value());
        }
        if (rule.scope() != RuleScope.FIELD) {
            return false;
        }
        String target = rule.target().value();
        return target.equals(field.code().value())
                || target.equals(entity.code().value() + "." + field.code().value());
    }

    private static String dictionaryCode(LogicalField field) {
        return field.dictionaryCode() == null ? null : field.dictionaryCode().value();
    }

    private static String check(QualityRule rule, LogicalField field, DictionaryItem dictionary, Masking masking) {
        return switch (rule.type()) {
            case LENGTH -> {
                Integer effective = field.length() != null ? field.length()
                        : dictionary == null ? null : dictionary.length();
                int max = rule.intParam(Integer.MAX_VALUE, "max", "maxLength");
                yield effective != null && effective > max
                        ? "length " + effective + " exceeds " + max
                        : null;
            }
            case NOT_NULL -> field.required() ? null : "field must be required";
            case MASK_COVERAGE -> masking == null || masking == Masking.NONE
                    ? "sensitive field must be masked"
                    : null;
            case RANGE -> {
                Integer effective = field.length() != null ? field.length()
                        : dictionary == null ? null : dictionary.length();
                int min = rule.intParam(Integer.MIN_VALUE, "min", "minValue");
                int max = rule.intParam(Integer.MAX_VALUE, "max", "maxValue");
                yield effective != null && (effective < min || effective > max)
                        ? "value " + effective + " outside [" + min + ", " + max + "]"
                        : null;
            }
            case PATTERN -> {
                String pattern = String.valueOf(rule.params().getOrDefault("regex",
                        rule.params().getOrDefault("pattern", "")));
                yield dictionary != null && dictionary.pattern() != null && !dictionary.pattern().equals(pattern)
                        ? "pattern does not match rule"
                        : null;
            }
            case ENUM -> null;
        };
    }
}
