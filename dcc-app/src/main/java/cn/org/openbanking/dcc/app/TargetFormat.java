package cn.org.openbanking.dcc.app;

/** Protocol-neutral render formats; the concrete renderer lives in dcc-generator. */
public enum TargetFormat {
    DDL,
    OPENAPI,
    DTO,
    VALIDATION
}
