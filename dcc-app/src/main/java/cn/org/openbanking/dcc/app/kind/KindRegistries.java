package cn.org.openbanking.dcc.app.kind;

import cn.org.openbanking.dcc.app.IdGenerator;
import cn.org.openbanking.dcc.app.governance.RuleEvaluator;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.governance.QualityRuleRepository;
import cn.org.openbanking.dcc.domain.model.ChangeRequestStore;
import cn.org.openbanking.dcc.domain.model.EntityRepository;
import cn.org.openbanking.dcc.domain.platform.EntityQuota;

import java.time.Clock;
import java.util.List;

/**
 * Default registries for convenience constructors. Dependencies an operation does not use may be
 * null; production wiring builds the same three handlers as Spring beans instead.
 */
public final class KindRegistries {

    private KindRegistries() {
    }

    public record Registries(HandlerRegistry<ApplyKindHandler> apply,
                             HandlerRegistry<ValidateKindHandler> validate,
                             HandlerRegistry<DescribeKindHandler> describe,
                             HandlerRegistry<PublishKindHandler> publish,
                             HandlerRegistry<SearchKindHandler> search,
                             HandlerRegistry<ImpactKindHandler> impact) {
    }

    public static Registries of(ConceptRepository concepts, DictionaryRepository dictionaries,
                                EntityRepository entities, ReferenceCounter references,
                                ChangeRequestStore changeRequests, EntityQuota quota,
                                QualityRuleRepository rules, RuleEvaluator evaluator,
                                IdGenerator ids, Clock clock) {
        var concept = new ConceptKindHandler(concepts, references, ids);
        var dictionary = new DictionaryKindHandler(dictionaries, references, ids);
        var entity = new EntityKindHandler(entities, dictionaries, references, changeRequests, quota,
                rules, evaluator, ids, clock);
        return new Registries(
                new HandlerRegistry<>(List.of(concept, dictionary, entity)),
                new HandlerRegistry<>(List.of(concept, dictionary, entity)),
                new HandlerRegistry<>(List.of(concept, dictionary, entity)),
                new HandlerRegistry<>(List.of(concept, dictionary, entity)),
                new HandlerRegistry<>(List.of(concept, dictionary, entity)),
                new HandlerRegistry<>(List.of(concept, dictionary, entity)));
    }
}
