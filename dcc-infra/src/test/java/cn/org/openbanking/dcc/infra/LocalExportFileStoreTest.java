package cn.org.openbanking.dcc.infra;

import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import cn.org.openbanking.dcc.infra.export.LocalExportFileStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Local export directory is created on demand and never escapes its configured root. */
class LocalExportFileStoreTest {

    @TempDir
    Path tempDir;

    @Test
    void saveCreatesDirectoryAndReturnsPathInsideIt() throws IOException {
        Path root = tempDir.resolve("nested/exports");
        LocalExportFileStore store = new LocalExportFileStore(root.toString());

        Path written = store.savePath("job-api.md", "content".getBytes(StandardCharsets.UTF_8));

        assertThat(written).isEqualTo(root.resolve("job-api.md"));
        assertThat(Files.readString(written)).isEqualTo("content");
        assertThat(store.resolve("job-api.md")).isEqualTo(written.toString());
        assertThatThrownBy(() -> store.resolvePath("../escape.md"))
                .isInstanceOf(ValidationFailedException.class);
    }
}
