package cn.org.openbanking.dcc.domain.governance;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/** One immutable audit record: who did what, to which target, when. */
public record AuditEntry(String actor, String action, String targetType, String targetCode,
                         Map<String, Object> detail, Instant at) {

    public AuditEntry {
        Objects.requireNonNull(actor, "actor");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(targetType, "targetType");
        Objects.requireNonNull(targetCode, "targetCode");
        Objects.requireNonNull(at, "at");
        detail = detail == null ? Map.of() : Map.copyOf(detail);
    }
}
