package cn.org.openbanking.dcc.app.list;

import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.domain.catalog.Concept;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.catalog.ReferenceKind;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationStore;
import cn.org.openbanking.dcc.domain.materialize.TablePlacement;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;

/** Tenant-scoped listing for the console; all reads go through the same ports as search. */
public class ListUseCase {

    public static final int DEFAULT_LIMIT = 50;
    public static final int MAX_LIMIT = 200;

    public record Entry(String kind, String code, String name, String status, String version,
                        String summary, int usageCount) {
    }

    public record Version(String code, String version, String name, String status, String description) {
    }

    public record MaterializationView(UUID id, String entityCode, String entityVersion, String applicationCode,
                                      String targetKind, String targetName, TablePlacement placement) {
    }

    private final ConceptRepository concepts;
    private final DictionaryRepository dictionaries;
    private final EntityRepository entities;
    private final MaterializationStore materializations;
    private final ReferenceCounter references;

    public ListUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities,
                       MaterializationStore materializations, ReferenceCounter references) {
        this.concepts = concepts;
        this.dictionaries = dictionaries;
        this.entities = entities;
        this.materializations = materializations;
        this.references = references;
    }

    @Transactional(readOnly = true)
    public List<Entry> concepts(String query, int limit) {
        return candidates(query, limit, concepts::search, concept -> concept.code().value(),
                concept -> concept.name() + " " + concept.definition()).stream()
                .map(concept -> new Entry(MetadataKind.CONCEPT.name(), concept.code().value(), concept.name(),
                        concept.status().name(), null, concept.definition(),
                        references.countFrom(ReferenceKind.ENTITY, concept.code())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Entry> dictionaries(String query, int limit) {
        return candidates(query, limit, dictionaries::search, item -> item.code().value(),
                item -> item.name() + " " + summary(item)).stream()
                .map(item -> new Entry(MetadataKind.DICTIONARY.name(), item.code().value(), item.name(),
                        item.status().name(), null, summary(item),
                        references.countFrom(ReferenceKind.ENTITY, item.code())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Entry> entities(String query, int limit) {
        return candidates(query, limit, entities::search, entity -> entity.code().value(),
                entity -> entity.name() + " " + entity.description()).stream()
                .map(entity -> new Entry(MetadataKind.ENTITY.name(), entity.code().value(), entity.name(),
                        entity.status().name(), entity.version().toString(),
                        entity.description() == null ? entity.name() : entity.description(),
                        references.countFrom(ReferenceKind.MATERIALIZATION, entity.code())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Version> versions(String code) {
        if (code == null || code.isBlank()) {
            throw new ValidationFailedException("code is required", "code");
        }
        return entities.versions(new Code(code)).stream()
                .sorted(Comparator.comparing(LogicalEntity::version))
                .map(entity -> new Version(entity.code().value(), entity.version().toString(), entity.name(),
                        entity.status().name(), entity.description()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MaterializationView> materializations(String application) {
        List<Materialization> rows = application == null || application.isBlank()
                ? materializations.findAll() : materializations.findByApplication(new Code(application));
        return rows.stream()
                .sorted(Comparator.comparing((Materialization row) -> row.targetName())
                        .thenComparing(row -> row.entityCode().value()))
                .map(row -> new MaterializationView(row.id(), row.entityCode().value(),
                        row.entityVersion().toString(), row.applicationCode().value(), row.targetKind().name(),
                        row.targetName(), row.placement()))
                .toList();
    }

    /** An empty query means "all of this tenant"; search ports already scope by tenant. */
    private <T> List<T> candidates(String query, int limit, BiFunction<String, Integer, List<T>> search,
                                   Function<T, String> code, Function<T, String> text) {
        int effective = effectiveLimit(limit);
        boolean all = query == null || query.isBlank();
        String needle = all ? "" : query.trim().toLowerCase(Locale.ROOT);
        return search.apply(all ? "" : query, all ? Integer.MAX_VALUE : effective).stream()
                .filter(row -> all || contains(needle, code.apply(row), text.apply(row)))
                .sorted(Comparator.comparing(code))
                .limit(effective)
                .toList();
    }

    private static boolean contains(String needle, String... fields) {
        for (String field : fields) {
            if (field != null && field.toLowerCase(Locale.ROOT).contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static int effectiveLimit(int requested) {
        return requested <= 0 ? DEFAULT_LIMIT : Math.min(requested, MAX_LIMIT);
    }

    private static String summary(DictionaryItem item) {
        StringBuilder text = new StringBuilder(item.dataType().name());
        if (item.length() != null) {
            text.append('(').append(item.length()).append(')');
        }
        if (item.required()) {
            text.append(", required");
        }
        if (item.pattern() != null) {
            text.append(", pattern ").append(item.pattern());
        }
        return text.toString();
    }
}
