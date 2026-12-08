package cn.org.openbanking.dcc.domain.governance;

/** One rule breach, reported by {@link RuleEvaluator}. */
public record RuleViolation(String code, String field, String severity, String message) {
}
