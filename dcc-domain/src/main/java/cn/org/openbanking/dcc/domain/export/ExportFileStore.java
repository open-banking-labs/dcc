package cn.org.openbanking.dcc.domain.export;

/**
 * Outbound port for local export files. Paths cross layer boundaries as strings so the domain
 * stays free of IO types; adapters convert them to and from {@code java.nio.file.Path}.
 */
public interface ExportFileStore {

    String save(String fileName, byte[] content);

    String resolve(String fileName);
}
