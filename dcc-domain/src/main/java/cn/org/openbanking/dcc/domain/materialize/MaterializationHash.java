package cn.org.openbanking.dcc.domain.materialize;

import java.util.Objects;

/**
 * Compatibility facade over {@link MaterializationDigest}: callers keep the same API while mapping,
 * artifacts and drift detection share one canonical hash.
 */
public final class MaterializationHash {

    public record Fingerprint(String ref, String contentHash) {
    }

    /** Rebuilds the L4 identity from the L3 projection itself. */
    public static Fingerprint of(Materialization materialization) {
        Objects.requireNonNull(materialization, "materialization");
        String ref = materialization.applicationCode().value() + "." + materialization.targetName();
        return new Fingerprint(ref, MaterializationDigest.of(materialization));
    }
}
