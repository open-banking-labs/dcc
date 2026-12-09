package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.shared.ContentHash;

import java.util.Objects;

/** Pure canonical form shared by mapping and drift detection; no IO, no framework. */
public final class MaterializationHash {

    public record Fingerprint(String ref, String contentHash) {
    }

    /** Rebuilds the L4 identity from the L3 projection itself. */
    public static Fingerprint of(Materialization materialization) {
        Objects.requireNonNull(materialization, "materialization");
        String ref = materialization.applicationCode().value() + "." + materialization.targetName();
        String canonical = materialization.id() + "|" + ref + "|"
                + materialization.fieldMappings().stream().map(FieldMapping::targetField).sorted().toList();
        return new Fingerprint(ref, "sha256:" + ContentHash.sha256(canonical));
    }
}
