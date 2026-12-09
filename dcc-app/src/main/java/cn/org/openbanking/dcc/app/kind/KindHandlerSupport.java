package cn.org.openbanking.dcc.app.kind;

import cn.org.openbanking.dcc.app.dictionary.DescribeUseCase;
import cn.org.openbanking.dcc.app.entity.ValidateUseCase;
import cn.org.openbanking.dcc.app.impact.ImpactUseCase;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.Reference;
import cn.org.openbanking.dcc.domain.model.BreakingRequiresApprovalException;
import cn.org.openbanking.dcc.domain.model.ChangeKind;
import cn.org.openbanking.dcc.domain.shared.DomainException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Kind-independent pieces shared by the three kind handlers. */
final class KindHandlerSupport {

    private KindHandlerSupport() {
    }

    static ValidateUseCase.Result validate(Runnable build) {
        List<ValidateUseCase.Violation> violations = new ArrayList<>();
        ChangeKind changeKind = null;
        try {
            build.run();
        } catch (DomainException error) {
            if (error instanceof BreakingRequiresApprovalException) {
                changeKind = ChangeKind.BREAKING;
            }
            violations.addAll(violations(error));
        }
        return new ValidateUseCase.Result(violations.isEmpty(), changeKind, List.copyOf(violations), List.of());
    }

    private static List<ValidateUseCase.Violation> violations(DomainException error) {
        String path = path(error);
        Object reported = error.details().get("violations");
        if (reported instanceof List<?> items && !items.isEmpty()) {
            return items.stream()
                    .map(item -> new ValidateUseCase.Violation(error.code(), path, String.valueOf(item), fix(error.code())))
                    .toList();
        }
        return List.of(new ValidateUseCase.Violation(error.code(), path, error.getMessage(), fix(error.code())));
    }

    private static String path(DomainException error) {
        Object value = error.details().get("path");
        if (value == null) {
            value = error.details().get("violation");
        }
        if (value instanceof String text && !text.isBlank()) {
            return text;
        }
        Object field = error.details().get("fieldCode");
        if (field instanceof String text && !text.isBlank()) {
            return "fields." + text;
        }
        return error.code().equals("IDENTITY_AMBIGUOUS") ? "fields" : "payload";
    }

    private static String fix(String code) {
        return switch (code) {
            case "IDENTITY_AMBIGUOUS" -> "mark exactly one field as identity=true";
            case "IDENTITY_FIELD_INVALID" -> "identity fields must be required and not derived";
            case "CODE_DUPLICATE" -> "reuse the existing code or choose another";
            case "CONSTRAINT_LOOSER" -> "tighten the field constraint to the upstream dictionary";
            case "FIELD_DICTIONARY_MISSING" -> "add dictionaryCode or inlineType plus derivedExpression";
            case "FIELD_TYPE_AMBIGUOUS" -> "choose either dictionaryCode or inlineType";
            case "BREAKING_REQUIRES_APPROVAL" -> "submit a ChangeRequest and wait for approval";
            default -> "see message";
        };
    }

    static DescribeUseCase.DictionaryRef ref(DictionaryItem item) {
        return new DescribeUseCase.DictionaryRef(item.code().value(), item.dataType().name(), item.required(),
                item.length(), item.precision(), item.scale(), item.pattern(), item.enumValues(),
                item.sensitivity().name(), item.status().name());
    }

    static String dictionarySummary(DictionaryItem item) {
        StringBuilder summary = new StringBuilder(item.dataType().name());
        if (item.length() != null) {
            summary.append('(').append(item.length()).append(')');
        }
        if (item.precision() != null) {
            summary.append('(').append(item.precision()).append(',').append(item.scale()).append(')');
        }
        if (item.required()) {
            summary.append(", required");
        }
        if (item.pattern() != null) {
            summary.append(", pattern ").append(item.pattern());
        }
        return summary.toString();
    }

    static double score(String query, String... fields) {
        String needle = query.trim().toLowerCase(Locale.ROOT);
        double best = 0;
        for (String field : fields) {
            if (field == null) {
                continue;
            }
            String haystack = field.toLowerCase(Locale.ROOT);
            if (haystack.equals(needle)) {
                best = Math.max(best, 1.0);
            } else if (haystack.contains(needle) || needle.contains(haystack)) {
                best = Math.max(best, 0.9);
            }
        }
        return best;
    }

    static ImpactUseCase.Result impacts(List<Reference> found, String change) {
        String severity = breaking(change) ? "BREAKING" : "INFO";
        List<ImpactUseCase.Impact> impacts = found.stream()
                .map(item -> new ImpactUseCase.Impact(item.kind().name(), item.code(), item.field(),
                        "references", severity))
                .toList();
        return new ImpactUseCase.Result(impacts.size(), impacts);
    }

    private static boolean breaking(String change) {
        if (change == null) {
            return true;
        }
        return switch (change.trim().toUpperCase(Locale.ROOT)) {
            case "DEPRECATE", "DELETE", "REMOVE", "RENAME" -> true;
            default -> false;
        };
    }
}
