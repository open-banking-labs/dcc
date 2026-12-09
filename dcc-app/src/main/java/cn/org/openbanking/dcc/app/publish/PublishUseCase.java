package cn.org.openbanking.dcc.app.publish;

import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.domain.catalog.Concept;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import org.springframework.transaction.annotation.Transactional;

/** Moves a draft object to ACTIVE so it can be governed and released. */
public class PublishUseCase {

    public record Result(String code, String status, String version) {
    }

    private final ConceptRepository concepts;
    private final DictionaryRepository dictionaries;
    private final EntityRepository entities;

    public PublishUseCase(ConceptRepository concepts, DictionaryRepository dictionaries, EntityRepository entities) {
        this.concepts = concepts;
        this.dictionaries = dictionaries;
        this.entities = entities;
    }

    @Transactional
    public Result execute(MetadataKind kind, String code) {
        Code target = new Code(code);
        return switch (kind) {
            case CONCEPT -> {
                Concept concept = concepts.findByCode(target)
                        .orElseThrow(() -> new NotFoundException("Concept not found: " + code));
                Concept active = concepts.save(concept.activate());
                yield new Result(active.code().value(), active.status().name(), null);
            }
            case DICTIONARY -> {
                DictionaryItem item = dictionaries.findByCode(target)
                        .orElseThrow(() -> new NotFoundException("Dictionary item not found: " + code));
                DictionaryItem active = dictionaries.save(item.activate());
                yield new Result(active.code().value(), active.status().name(), null);
            }
            case ENTITY -> {
                LogicalEntity entity = entities.findCurrent(target)
                        .orElseThrow(() -> new NotFoundException("Entity not found: " + code));
                LogicalEntity active = entities.save(entity.publish());
                yield new Result(active.code().value(), active.status().name(), active.version().toString());
            }
        };
    }
}
