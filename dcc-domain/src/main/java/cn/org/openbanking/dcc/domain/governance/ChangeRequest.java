package cn.org.openbanking.dcc.domain.governance;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ConflictException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** L5 approval record for a breaking change. Immutable; decisions return a new instance. */
public final class ChangeRequest {

    private final UUID id;
    private final Code target;
    private final String targetType;
    private final String changeKind;
    private final Map<String, Object> diff;
    private final ChangeRequestStatus status;
    private final String requestedBy;
    private final Instant requestedAt;
    private final String decidedBy;
    private final Instant decidedAt;
    private final String decisionNote;

    private ChangeRequest(UUID id, Code target, String targetType, String changeKind, Map<String, Object> diff,
                          ChangeRequestStatus status, String requestedBy, Instant requestedAt,
                          String decidedBy, Instant decidedAt, String decisionNote) {
        this.id = Objects.requireNonNull(id, "id");
        this.target = Objects.requireNonNull(target, "target");
        this.targetType = Objects.requireNonNull(targetType, "targetType");
        this.changeKind = Objects.requireNonNull(changeKind, "changeKind");
        this.diff = Collections.unmodifiableMap(new LinkedHashMap<>(diff));
        this.status = Objects.requireNonNull(status, "status");
        this.requestedBy = requestedBy;
        this.requestedAt = requestedAt;
        this.decidedBy = decidedBy;
        this.decidedAt = decidedAt;
        this.decisionNote = decisionNote;
    }

    public static ChangeRequest create(UUID id, Code target, String targetType, String changeKind,
                                       Map<String, Object> diff, String requestedBy, Instant requestedAt) {
        return new ChangeRequest(id, target, targetType, changeKind, diff, ChangeRequestStatus.PENDING,
                requestedBy, requestedAt, null, null, null);
    }

    public static ChangeRequest restore(UUID id, Code target, String targetType, String changeKind,
                                        Map<String, Object> diff, ChangeRequestStatus status, String requestedBy,
                                        Instant requestedAt, String decidedBy, Instant decidedAt, String note) {
        return new ChangeRequest(id, target, targetType, changeKind, diff, status, requestedBy, requestedAt,
                decidedBy, decidedAt, note);
    }

    public ChangeRequest approve(DecisionPayload decision) {
        requirePending();
        return decided(ChangeRequestStatus.APPROVED, decision.actor(), decision.at(), decision.note());
    }

    public ChangeRequest approve(String actor, Instant at) {
        return approve(new DecisionPayload(actor, at, null));
    }

    public ChangeRequest reject(String actor, Instant at) {
        requirePending();
        return decided(ChangeRequestStatus.REJECTED, actor, at, null);
    }

    public UUID id() {
        return id;
    }

    public Code target() {
        return target;
    }

    public String targetType() {
        return targetType;
    }

    public String changeKind() {
        return changeKind;
    }

    public Map<String, Object> diff() {
        return diff;
    }

    public ChangeRequestStatus status() {
        return status;
    }

    public String requestedBy() {
        return requestedBy;
    }

    public Instant requestedAt() {
        return requestedAt;
    }

    public String decidedBy() {
        return decidedBy;
    }

    public Instant decidedAt() {
        return decidedAt;
    }

    public String decisionNote() {
        return decisionNote;
    }

    /** Short, deterministic description of what this change does. */
    public String diffSummary() {
        if (diff.containsKey("op")) {
            return diff.get("op") + " " + diff.getOrDefault("fieldCode", "");
        }
        List<String> parts = new ArrayList<>();
        diff.forEach((key, value) -> parts.add(key + "=" + value));
        return String.join("; ", parts);
    }

    private void requirePending() {
        if (status != ChangeRequestStatus.PENDING) {
            throw new ConflictException("Change request is already " + status);
        }
    }

    private ChangeRequest decided(ChangeRequestStatus next, String actor, Instant at, String note) {
        return new ChangeRequest(id, target, targetType, changeKind, diff, next, requestedBy, requestedAt,
                actor, at, note);
    }
}
