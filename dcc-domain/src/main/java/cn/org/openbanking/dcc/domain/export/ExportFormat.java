package cn.org.openbanking.dcc.domain.export;

/** File formats produced by the built-in export templates. */
public enum ExportFormat {
    MARKDOWN("md", "text/markdown"),
    HTML("html", "text/html"),
    DOCX("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    SQL("sql", "text/x-sql");

    private final String extension;
    private final String mediaType;

    ExportFormat(String extension, String mediaType) {
        this.extension = extension;
        this.mediaType = mediaType;
    }

    public String extension() {
        return extension;
    }

    public String mediaType() {
        return mediaType;
    }
}
