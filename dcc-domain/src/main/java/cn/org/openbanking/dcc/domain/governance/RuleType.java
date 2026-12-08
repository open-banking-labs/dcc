package cn.org.openbanking.dcc.domain.governance;

/** Kind of constraint a quality rule expresses. */
public enum RuleType {
    NOT_NULL,
    ENUM,
    PATTERN,
    LENGTH,
    RANGE,
    MASK_COVERAGE
}
