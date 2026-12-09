package cn.org.openbanking.dcc.domain.export;

/** Stable template codes for the built-in export templates. */
public enum ExportType {
    API_DOC("default-api-doc"),
    DICTIONARY("default-dictionary"),
    DDL("default-ddl");

    private final String templateCode;

    ExportType(String templateCode) {
        this.templateCode = templateCode;
    }

    public String templateCode() {
        return templateCode;
    }
}
