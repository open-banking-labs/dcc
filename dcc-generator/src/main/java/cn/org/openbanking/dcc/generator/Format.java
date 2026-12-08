package cn.org.openbanking.dcc.generator;

/** The four derived carriers supported by the generator. */
public enum Format {
    DDL("sql", "text/x-sql"),
    OPENAPI("openapi.json", "application/json"),
    DTO("java", "text/x-java-source"),
    VALIDATION("java", "text/x-java-source");

    private final String extension;
    private final String mediaType;

    Format(String extension, String mediaType) {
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
