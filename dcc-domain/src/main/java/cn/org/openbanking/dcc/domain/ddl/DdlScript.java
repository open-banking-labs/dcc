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
                        String dialectCode, String script, String checksum, Instant createdAt) {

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

    public static DdlScript create(UUID id, TenantId tenant, String applicationCode, String targetRef,
                                   String entityCode, String fromVersion, String toVersion, String scriptVersion,
                                   String description, String dialectCode, String script, Instant createdAt) {
        return new DdlScript(id, tenant, applicationCode, targetRef, entityCode, fromVersion, toVersion,
                scriptVersion, description, dialectCode, script, ContentHash.sha256(script), createdAt);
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
