package cn.org.openbanking.dcc.metaref;

/** One build-time validation failure. */
public record Violation(String code, String target, String message) {

    public static final String UNKNOWN_ENTITY = "UNKNOWN_ENTITY";
    public static final String UNKNOWN_VERSION = "UNKNOWN_VERSION";
    public static final String UNKNOWN_FIELD = "UNKNOWN_FIELD";
}
