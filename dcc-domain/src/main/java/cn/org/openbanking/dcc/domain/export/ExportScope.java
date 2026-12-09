package cn.org.openbanking.dcc.domain.export;

import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

import java.util.List;

/**
 * Export scope. With no application and no codes the export covers the whole tenant. Codes are
 * interpreted per type: dictionary code, entity code, table target or API targetName.
 */
public record ExportScope(String applicationCode, List<String> codes, boolean all) {

    public ExportScope {
        codes = codes == null ? List.of() : List.copyOf(codes);
        applicationCode = normalize(applicationCode);
        for (String code : codes) {
            if (code == null || code.isBlank()) {
                throw new ValidationFailedException("codes must not contain blank values", "codes");
            }
        }
        boolean requested = applicationCode != null || !codes.isEmpty();
        if (all && requested) {
            throw new ValidationFailedException("all scope cannot be combined with application or codes", "scope");
        }
        all = !requested;
    }

    public static ExportScope tenant() {
        return new ExportScope(null, List.of(), true);
    }

    public static ExportScope application(String applicationCode) {
        return new ExportScope(applicationCode, List.of(), false);
    }

    public static ExportScope codes(List<String> codes) {
        return new ExportScope(null, codes, false);
    }

    public static ExportScope of(String applicationCode, List<String> codes) {
        return new ExportScope(applicationCode, codes, false);
    }

    public boolean matchesApplication(String candidate) {
        return applicationCode == null || applicationCode.equals(candidate);
    }

    public boolean matchesCode(String candidate) {
        return codes.isEmpty() || codes.contains(candidate);
    }

    public String description() {
        if (all) {
            return "整个租户";
        }
        StringBuilder text = new StringBuilder();
        if (applicationCode != null) {
            text.append("应用 ").append(applicationCode);
        }
        if (!codes.isEmpty()) {
            if (!text.isEmpty()) {
                text.append("，");
            }
            text.append("codes ").append(String.join(", ", codes));
        }
        return text.toString();
    }

    private static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
