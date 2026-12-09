package cn.org.openbanking.dcc.app.publish;

import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.kind.HandlerRegistry;
import cn.org.openbanking.dcc.app.kind.KindRegistries;
import cn.org.openbanking.dcc.app.kind.PublishKindHandler;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.springframework.transaction.annotation.Transactional;

/** Moves a draft object to ACTIVE; activation itself lives in {@link PublishKindHandler}s. */
public class PublishUseCase {

    public record Result(String code, String status, String version) {
    }

    private final HandlerRegistry<PublishKindHandler> handlers;

    public PublishUseCase(ConceptRepository concepts, DictionaryRepository dictionaries,
                          EntityRepository entities) {
        this(KindRegistries.of(concepts, dictionaries, entities, null, null, null, null, null, null, null)
                .publish());
    }

    public PublishUseCase(HandlerRegistry<PublishKindHandler> handlers) {
        this.handlers = handlers;
    }

    @Transactional
    public Result execute(MetadataKind kind, String code) {
        if (kind == null) {
            throw new ValidationFailedException("kind is required", "kind");
        }
        if (code == null || code.isBlank()) {
            throw new ValidationFailedException("code is required", "code");
        }
        return handlers.require(kind).publish(code);
    }
}
