package cn.org.openbanking.dcc.domain.shared;

/** DRAFT -&gt; ACTIVE -&gt; DEPRECATED; DEPRECATED stays resolvable but cannot be newly referenced. */
public enum LifecycleStatus {
    DRAFT,
    ACTIVE,
    DEPRECATED;

    public boolean canTransitionTo(LifecycleStatus next) {
        return switch (this) {
            case DRAFT -> next == ACTIVE || next == DEPRECATED;
            case ACTIVE -> next == DEPRECATED;
            case DEPRECATED -> false;
        };
    }

    public boolean isPublished() {
        return this == ACTIVE || this == DEPRECATED;
    }

    /** Draft items may be referenced while a graph is being built; only deprecated items are closed. */
    public boolean canBeNewlyReferenced() {
        return this != DEPRECATED;
    }
}
