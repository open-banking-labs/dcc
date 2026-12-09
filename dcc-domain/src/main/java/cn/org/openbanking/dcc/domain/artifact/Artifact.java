package cn.org.openbanking.dcc.domain.artifact;

import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.shared.TenantId;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** L4 carrier: a derived, read-only projection of one L3 materialization. */
public record Artifact(UUID id, TenantId tenant, UUID materializationId, TargetKind kind,
                       String ref, String contentHash, Instant createdAt) {

    public Artifact {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(tenant, "tenant");
        Objects.requireNonNull(materializationId, "materializationId");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(createdAt, "createdAt");
        if (ref == null || ref.isBlank()) {
            throw new ValidationFailedException("ref is required", "ref");
        }
        if (contentHash == null || contentHash.isBlank()) {
            throw new ValidationFailedException("contentHash is required", "contentHash");
        }
    }

    public static Artifact create(UUID id, TenantId tenant, UUID materializationId, TargetKind kind,
                                  String ref, String contentHash, Instant createdAt) {
        return new Artifact(id, tenant, materializationId, kind, ref, contentHash, createdAt);
    }
}
