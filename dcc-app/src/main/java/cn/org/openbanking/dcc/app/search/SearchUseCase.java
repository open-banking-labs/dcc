package cn.org.openbanking.dcc.app.search;

import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.domain.catalog.Concept;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.catalog.ReferenceKind;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Cross-kind reuse search; usageCount comes from the real reference projection. */
public final class SearchUseCase {

    public record Command(String query, List<String> kinds, int limit) {
    }

    public record Hit(String kind, String code, String name, String summary, String status,
                      int usageCount, double score) {
    }

    public record Result(List<Hit> results) {
    }

    private final ConceptRepository concepts;
    private final DictionaryRepository dictionaries;
    private final EntityRepository entities;
    private final ReferenceCounter references;

    public SearchUseCase(ConceptRepository concepts, DictionaryRepository dictionaries,
                         EntityRepository entities, ReferenceCounter references) {
        this.concepts = concepts;
        this.dictionaries = dictionaries;
        this.entities = entities;
        this.references = references;
    }

    @Transactional(readOnly = true)
    public Result execute(Command command) {
        if (command.query() == null || command.query().isBlank()) {
            throw new ValidationFailedException("query is required", "query");
        }
        if (command.limit() <= 0) {
            throw new ValidationFailedException("limit must be positive", "limit");
        }
        List<String> kinds = command.kinds() == null || command.kinds().isEmpty()
                ? List.of(MetadataKind.CONCEPT.name(), MetadataKind.DICTIONARY.name(), MetadataKind.ENTITY.name())
                : command.kinds();

        List<Hit> hits = new ArrayList<>();
        for (String kind : kinds) {
            switch (kind) {
                case "CONCEPT", "DICTIONARY", "ENTITY" -> {
                }
                default -> throw new ValidationFailedException("Unsupported kind: " + kind, "kinds");
            }
        }
        if (kinds.contains(MetadataKind.CONCEPT.name())) {
            for (Concept concept : concepts.search(command.query(), command.limit())) {
                double score = score(command.query(), concept.code().value(), concept.name(),
                        concept.definition(), String.join(" ", concept.aliases()));
                if (score > 0) {
                    hits.add(new Hit(MetadataKind.CONCEPT.name(), concept.code().value(), concept.name(),
                            concept.definition(), concept.status().name(),
                            references.countFrom(ReferenceKind.ENTITY, concept.code()), score));
                }
            }
        }
        if (kinds.contains(MetadataKind.DICTIONARY.name())) {
            for (DictionaryItem item : dictionaries.search(command.query(), command.limit())) {
                double score = score(command.query(), item.code().value(), item.name(), dictionarySummary(item));
                if (score > 0) {
                    hits.add(new Hit(MetadataKind.DICTIONARY.name(), item.code().value(), item.name(),
                            dictionarySummary(item), item.status().name(),
                            references.countFrom(ReferenceKind.ENTITY, item.code()), score));
                }
            }
        }
        if (kinds.contains(MetadataKind.ENTITY.name())) {
            for (LogicalEntity entity : entities.search(command.query(), command.limit())) {
                double score = score(command.query(), entity.code().value(), entity.name(), entity.description());
                if (score > 0) {
                    hits.add(new Hit(MetadataKind.ENTITY.name(), entity.code().value(), entity.name(),
                            entity.description() == null ? entity.name() : entity.description(),
                            entity.status().name(), references.countFrom(ReferenceKind.MATERIALIZATION, entity.code()),
                            score));
                }
            }
        }
        hits.sort(Comparator.comparingDouble(Hit::score).reversed()
                .thenComparing(Hit::kind).thenComparing(Hit::code));
        return new Result(List.copyOf(hits.subList(0, Math.min(command.limit(), hits.size()))));
    }

    private static String dictionarySummary(DictionaryItem item) {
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

    private static double score(String query, String... fields) {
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
}
