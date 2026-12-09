package cn.org.openbanking.dcc.client;

import java.util.List;

/** Capability catalog for the current tenant, optionally filtered by application. */
public record ExportCatalogResponse(List<TypeView> types, List<FormatView> formats, List<TemplateView> templates,
                                    List<ApplicationView> applications, Counts counts) {

    public record TypeView(String type, List<String> formats, List<String> dialects, String templateCode,
                           String description) {

        public TypeView(String type, List<String> formats, List<String> dialects, String templateCode) {
            this(type, formats, dialects, templateCode, "");
        }
    }

    public record FormatView(String format, String extension, String mediaType) {
    }

    public record TemplateView(String code, String type, List<String> formats) {
    }

    public record ApplicationView(String code, int materializations) {
    }

    public record Counts(int dictionaries, int entities, int apis) {
    }
}
