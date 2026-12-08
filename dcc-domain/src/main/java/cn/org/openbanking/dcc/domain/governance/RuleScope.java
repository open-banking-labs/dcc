package cn.org.openbanking.dcc.domain.governance;

/** What a quality rule is attached to. TABLE/API are reserved for derived-carrier checks. */
public enum RuleScope {
    ENTITY,
    FIELD,
    TABLE,
    API
}
