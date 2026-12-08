package cn.org.openbanking.dcc.app;

/** One rendered carrier returned by the generation port. */
public record GeneratedArtifact(String name, String mediaType, String content, String sha256) {
}
