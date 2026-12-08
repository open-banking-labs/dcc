package cn.org.openbanking.dcc.domain.materialize;

/** Masking policy applied to a mapped field. */
public enum Masking {
    NONE,
    PARTIAL,
    FULL,
    HASH
}
