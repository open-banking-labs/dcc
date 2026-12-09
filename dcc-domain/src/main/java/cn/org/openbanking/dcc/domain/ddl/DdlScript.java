package cn.org.openbanking.dcc.domain.ddl;

import cn.org.openbanking.dcc.domain.shared.ContentHash;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Immutable L4 migration script; the checksum covers the exact script text that was generated. */
public record DdlScript(UUID id, TenantId tenant, String applicationCode, String targetRef, String entityCode,
                        String fromVersion, String toVersion, String scriptVersion, String description,
                        String dialectCode, String script, String checksum, boolean requiresReview,
                        Instant createdAt) {

    public DdlScript {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(tenant, "tenant");
        require(applicationCode, "applicationCode");
        require(targetRef, "targetRef");
        require(entityCode, "entityCode");
        require(toVersion, "toVersion");
        require(scriptVersion, "scriptVersion");
        require(description, "description");
        require(dialectCode, "dialectCode");
        require(script, "script");
        require(checksum, "checksum");
        Objects.requireNonNull(createdAt, "createdAt");
    }

    /** Backwards-compatible construction for automatically generated scripts. */
    public DdlScript(UUID id, TenantId tenant, String applicationCode, String targetRef, String entityCode,
                     String fromVersion, String toVersion, String scriptVersion, String description,
                     String dialectCode, String script, String checksum, Instant createdAt) {
        this(id, tenant, applicationCode, targetRef, entityCode, fromVersion, toVersion, scriptVersion,
                description, dialectCode, script, checksum, false, createdAt);
    }

    /** Convenience construction with the review flag after the timestamp. */
    public DdlScript(UUID id, TenantId tenant, String applicationCode, String targetRef, String entityCode,
                     String fromVersion, String toVersion, String scriptVersion, String description,
                     String dialectCode, String script, String checksum, Instant createdAt,
                     boolean requiresReview) {
        this(id, tenant, applicationCode, targetRef, entityCode, fromVersion, toVersion, scriptVersion,
                description, dialectCode, script, checksum, requiresReview, createdAt);
    }

    public static DdlScript create(UUID id, TenantId tenant, String applicationCode, String targetRef,
                                   String entityCode, String fromVersion, String toVersion, String scriptVersion,
                                   String description, String dialectCode, String script, Instant createdAt) {
        return create(id, tenant, applicationCode, targetRef, entityCode, fromVersion, toVersion, scriptVersion,
                description, dialectCode, script, false, createdAt);
    }

    public static DdlScript create(UUID id, TenantId tenant, String applicationCode, String targetRef,
                                   String entityCode, String fromVersion, String toVersion, String scriptVersion,
                                   String description, String dialectCode, String script, boolean requiresReview,
                                   Instant createdAt) {
        return new DdlScript(id, tenant, applicationCode, targetRef, entityCode, fromVersion, toVersion,
                scriptVersion, description, dialectCode, script, ContentHash.sha256(script), requiresReview,
                createdAt);
    }

    /** Static factory variant with the review flag after the timestamp. */
    public static DdlScript create(UUID id, TenantId tenant, String applicationCode, String targetRef,
                                   String entityCode, String fromVersion, String toVersion, String scriptVersion,
                                   String description, String dialectCode, String script, Instant createdAt,
                                   boolean requiresReview) {
        return create(id, tenant, applicationCode, targetRef, entityCode, fromVersion, toVersion, scriptVersion,
                description, dialectCode, script, requiresReview, createdAt);
    }

    /** True when this target already carries a script for the same entity version transition. */
    public boolean isSameChange(String candidateEntityCode, String candidateFrom, String candidateTo) {
        return entityCode.equals(candidateEntityCode)
                && Objects.equals(fromVersion, candidateFrom)
                && toVersion.equals(candidateTo);
    }

    private static void require(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ValidationFailedException(field + " is required", field);
        }
    }
}
