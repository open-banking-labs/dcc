package cn.org.openbanking.dcc.client;

import java.util.List;

/** Generate result; modelRef is the authoritative identity of the generated carrier. */
public record GenerateResponse(String modelRef, List<GeneratedFileResponse> files) {

    public record GeneratedFileResponse(String name, String mediaType, String content, String sha256) {
    }
}
