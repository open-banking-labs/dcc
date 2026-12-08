package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.shared.ContentHash;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** In-memory generated carrier. Nothing is written to disk by the generator. */
public record GeneratedFile(String name, String mediaType, String content, String sha256) {

    public GeneratedFile {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(mediaType, "mediaType");
        Objects.requireNonNull(content, "content");
        if (sha256 == null || sha256.isBlank()) {
            sha256 = ContentHash.sha256(content);
        }
    }

    public GeneratedFile(String name, String mediaType, String content) {
        this(name, mediaType, content, null);
    }

    public byte[] bytes() {
        return content.getBytes(StandardCharsets.UTF_8);
    }
}
