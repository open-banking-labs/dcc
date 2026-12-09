package cn.org.openbanking.dcc.app.impact;

import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.kind.HandlerRegistry;
import cn.org.openbanking.dcc.app.kind.ImpactKindHandler;
import cn.org.openbanking.dcc.app.kind.KindRegistries;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Reads the real reference projection; kind-specific lookups live in {@link ImpactKindHandler}s. */
public class ImpactUseCase {

    public record Command(MetadataKind kind, String code, String change) {
    }

    public record Impact(String kind, String code, String field, String reason, String severity) {
    }

    public record Result(int total, List<Impact> impacts) {
    }

    private final HandlerRegistry<ImpactKindHandler> handlers;

    public ImpactUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities,
                         ReferenceCounter references) {
        this(KindRegistries.of(concepts, dictionaries, entities, references, null, null, null, null, null, null)
                .impact());
    }

    public ImpactUseCase(HandlerRegistry<ImpactKindHandler> handlers) {
        this.handlers = handlers;
    }

    @Transactional(readOnly = true)
    public Result execute(Command command) {
        if (command.kind() == null) {
            throw new ValidationFailedException("kind is required", "kind");
        }
        if (command.code() == null || command.code().isBlank()) {
            throw new ValidationFailedException("code is required", "code");
        }
        return handlers.require(command.kind()).impact(command);
    }
}
