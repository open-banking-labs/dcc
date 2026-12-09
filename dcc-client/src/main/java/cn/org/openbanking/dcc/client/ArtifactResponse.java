package cn.org.openbanking.dcc.client;

/** Read-only L4 carrier row; {@code code} is the carrier id. */
public record ArtifactResponse(String code, String ref, String kind, String contentHash) {
}
