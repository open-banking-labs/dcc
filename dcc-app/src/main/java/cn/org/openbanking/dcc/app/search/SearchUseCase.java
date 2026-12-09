package cn.org.openbanking.dcc.app.search;

import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.kind.HandlerRegistry;
import cn.org.openbanking.dcc.app.kind.KindRegistries;
import cn.org.openbanking.dcc.app.kind.SearchKindHandler;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Cross-kind reuse search; each kind contributes hits through a {@link SearchKindHandler}. */
public class SearchUseCase {

    public record Command(String query, List<String> kinds, int limit) {
    }

    public record Hit(String kind, String code, String name, String summary, String status,
                      int usageCount, double score) {
    }

    public record Result(List<Hit> results) {
    }

    private final HandlerRegistry<SearchKindHandler> handlers;

    public SearchUseCase(ConceptRepository concepts, DictionaryRepository dictionaries,
                         EntityRepository entities, ReferenceCounter references) {
        this(KindRegistries.of(concepts, dictionaries, entities, references, null, null, null, null, null, null)
                .search());
    }

    public SearchUseCase(HandlerRegistry<SearchKindHandler> handlers) {
        this.handlers = handlers;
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
                ? handlers.supportedKinds().stream().map(Enum::name).toList()
                : command.kinds();

        List<Hit> hits = new ArrayList<>();
        for (String name : kinds) {
            MetadataKind kind;
            try {
                kind = MetadataKind.valueOf(name);
            } catch (IllegalArgumentException error) {
                throw new ValidationFailedException("Unsupported kind: " + name, "kinds");
            }
            hits.addAll(handlers.require(kind).search(command.query(), command.limit()));
        }
        hits.sort(Comparator.comparingDouble(Hit::score).reversed()
                .thenComparing(Hit::kind).thenComparing(Hit::code));
        return new Result(List.copyOf(hits.subList(0, Math.min(command.limit(), hits.size()))));
    }
}
