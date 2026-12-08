package cn.org.openbanking.dcc.domain.governance;

import java.time.Instant;
import java.util.Objects;

/** Who decided, when, and why. */
public record DecisionPayload(String actor, Instant at, String note) {

    public DecisionPayload {
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(at, "at");
    }
}
