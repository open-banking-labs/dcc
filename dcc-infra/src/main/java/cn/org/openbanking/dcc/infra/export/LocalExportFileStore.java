package cn.org.openbanking.dcc.infra.export;

import cn.org.openbanking.dcc.domain.export.ExportFileStore;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Local export file directory; the only module that touches the file system. */
@Component
public class LocalExportFileStore implements ExportFileStore {

    private final Path root;

    public LocalExportFileStore(@Value("${dcc.export.dir:./exports}") String directory) {
        if (directory == null || directory.isBlank()) {
            throw new ValidationFailedException("dcc.export.dir is required", "dcc.export.dir");
        }
        this.root = Path.of(directory).toAbsolutePath().normalize();
    }

    @Override
    public String save(String fileName, byte[] content) {
        return savePath(fileName, content).toString();
    }

    @Override
    public String resolve(String fileName) {
        return resolvePath(fileName).toString();
    }

    /** Writes the bytes and returns the concrete local path. */
    public Path savePath(String fileName, byte[] content) {
        Path target = resolvePath(fileName);
        try {
            Files.createDirectories(root);
            return Files.write(target, content, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot write export file: " + target, e);
        }
    }

    /** Resolves a simple file name inside the configured directory, creating it on first use. */
    public Path resolvePath(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            throw new ValidationFailedException("fileName is required", "fileName");
        }
        Path name = Path.of(fileName).getFileName();
        if (name == null || name.toString().isBlank() || !name.toString().equals(fileName)) {
            throw new ValidationFailedException("fileName must be a simple file name", "fileName");
        }
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create export directory: " + root, e);
        }
        return root.resolve(name);
    }
}
