package cn.org.openbanking.dcc.infra.persistence;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/** Cheap tenant-local relevance scoring used by the persistence search ports. */
public final class SearchSupport {

    private SearchSupport() {
    }

    public static <T> List<T> rank(String query, List<T> candidates, int limit, Function<T, String>... fields) {
        return candidates.stream()
                .map(candidate -> new Scored<>(score(query, Arrays.stream(fields)
                        .map(field -> field.apply(candidate)).toArray(String[]::new)), candidate))
                .filter(scored -> scored.score() > 0)
                .sorted(Comparator.<Scored<T>>comparingDouble(scored -> scored.score()).reversed()
                        .thenComparing(scored -> String.valueOf(scored.value())))
                .limit(Math.max(limit, 0))
                .map(Scored::value)
                .toList();
    }

    public static double score(String query, String... fields) {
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

    private record Scored<T>(double score, T value) {
    }
}
