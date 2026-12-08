package cn.org.openbanking.dcc.domain.shared;

/** Ordered sensitivity levels; a field may never be less sensitive than its dictionary item. */
public enum Sensitivity {
    PUBLIC,
    INTERNAL,
    CONFIDENTIAL;

    public boolean atLeast(Sensitivity other) {
        return compareTo(other) >= 0;
    }
}
