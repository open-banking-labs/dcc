package cn.org.openbanking.dcc.domain.export;

import java.util.List;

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

    public List<ExportFormat> formats() {
        return switch (this) {
            case API_DOC -> List.of(ExportFormat.MARKDOWN, ExportFormat.HTML, ExportFormat.DOCX);
            case DICTIONARY -> List.of(ExportFormat.XLSX);
            case DDL -> List.of(ExportFormat.SQL);
        };
    }

    public List<ExportDialect> dialects() {
        return this == DDL ? List.of(ExportDialect.POSTGRESQL) : List.of();
    }
}
