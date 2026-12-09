package cn.org.openbanking.dcc.app.export;

import java.nio.file.Path;
import java.util.Objects;

/** In-memory render result; no IO happens in the generator. */
public record RenderedExport(String fileName, byte[] bytes) {

    public RenderedExport {
        Objects.requireNonNull(fileName, "fileName");
        Objects.requireNonNull(bytes, "bytes");
        if (fileName.isBlank() || bytes.length == 0) {
            throw new IllegalArgumentException("Export file name and content are required");
        }
        bytes = bytes.clone();
    }

    @Override
    public byte[] bytes() {
        return bytes.clone();
    }
}
