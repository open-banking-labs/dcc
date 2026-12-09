package cn.org.openbanking.dcc.app.kind;

import cn.org.openbanking.dcc.app.ApplyMode;
import cn.org.openbanking.dcc.app.Definitions;
import cn.org.openbanking.dcc.app.IdGenerator;
import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.concept.ApplyUseCase;
import cn.org.openbanking.dcc.app.dictionary.DescribeUseCase;
import cn.org.openbanking.dcc.app.entity.ValidateUseCase;
import cn.org.openbanking.dcc.app.impact.ImpactUseCase;
import cn.org.openbanking.dcc.app.publish.PublishUseCase;
import cn.org.openbanking.dcc.app.search.SearchUseCase;
import cn.org.openbanking.dcc.domain.catalog.Concept;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.catalog.ReferenceKind;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** All six capabilities for {@link MetadataKind#CONCEPT}. */
public final class ConceptKindHandler implements ApplyKindHandler, ValidateKindHandler, DescribeKindHandler,
        PublishKindHandler, SearchKindHandler, ImpactKindHandler {

    private final ConceptRepository concepts;
    private final ReferenceCounter references;
    private final IdGenerator ids;

    public ConceptKindHandler(ConceptRepository concepts, ReferenceCounter references, IdGenerator ids) {
        this.concepts = concepts;
        this.references = references;
        this.ids = ids;
    }

    @Override
    public MetadataKind kind() {
        return MetadataKind.CONCEPT;
    }

    @Override
    public ApplyUseCase.Result apply(ApplyUseCase.Command cmd) {
        Code code = Definitions.code(cmd.payload(), "code");
        Concept concept;
        if (cmd.mode() == ApplyMode.CREATE) {
            concept = Definitions.concept(cmd.payload(), ids.next(), concepts);
        } else {
            Concept existing = concepts.findByCode(code)
                    .orElseThrow(() -> new NotFoundException("Concept not found: " + code.value()));
            concept = Definitions.extendConcept(cmd.payload(), existing, concepts);
        }
        Concept saved = concepts.save(concept);
        return new ApplyUseCase.Result(saved.code().value(), null, saved.status().name(), null, null);
    }

    @Override
    public ValidateUseCase.Result validate(ValidateUseCase.Command cmd) {
        return KindHandlerSupport.validate(() ->
                Definitions.concept(cmd.payload(), UUID.randomUUID(), concepts));
    }

    @Override
    public DescribeUseCase.Result describe(DescribeUseCase.Command cmd) {
        Code code = new Code(cmd.code());
        Concept concept = concepts.findByCode(code)
                .orElseThrow(() -> new NotFoundException("Concept not found: " + code.value()));
        return new DescribeUseCase.Result(MetadataKind.CONCEPT, concept.code().value(), concept.name(),
                concept.status().name(), null, concept.definition(), concept.aliases(), concept.domainCode(),
                concept.owner(), concept.sensitivity().name(), List.of(), List.of());
    }

    @Override
    public PublishUseCase.Result publish(String code) {
        Code target = new Code(code);
        Concept concept = concepts.findByCode(target)
                .orElseThrow(() -> new NotFoundException("Concept not found: " + code));
        Concept active = concepts.save(concept.activate());
        return new PublishUseCase.Result(active.code().value(), active.status().name(), null);
    }

    @Override
    public List<SearchUseCase.Hit> search(String query, int limit) {
        List<SearchUseCase.Hit> hits = new ArrayList<>();
        for (Concept concept : concepts.search(query, limit)) {
            double score = KindHandlerSupport.score(query, concept.code().value(), concept.name(),
                    concept.definition(), String.join(" ", concept.aliases()));
            if (score > 0) {
                hits.add(new SearchUseCase.Hit(MetadataKind.CONCEPT.name(), concept.code().value(), concept.name(),
                        concept.definition(), concept.status().name(),
                        references.countFrom(ReferenceKind.ENTITY, concept.code()), score));
            }
        }
        return hits;
    }

    @Override
    public ImpactUseCase.Result impact(ImpactUseCase.Command cmd) {
        Code code = new Code(cmd.code().trim());
        if (concepts.findByCode(code).isEmpty()) {
            throw new NotFoundException("Concept not found: " + code.value());
        }
        return KindHandlerSupport.impacts(concepts.referencesOf(code), cmd.change());
    }
}
