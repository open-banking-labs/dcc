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
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.ReferenceCounter;
import cn.org.openbanking.dcc.domain.catalog.ReferenceKind;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** All six capabilities for {@link MetadataKind#DICTIONARY}. */
public final class DictionaryKindHandler implements ApplyKindHandler, ValidateKindHandler, DescribeKindHandler,
        PublishKindHandler, SearchKindHandler, ImpactKindHandler {

    private final DictionaryRepository dictionaries;
    private final ReferenceCounter references;
    private final IdGenerator ids;

    public DictionaryKindHandler(DictionaryRepository dictionaries, ReferenceCounter references, IdGenerator ids) {
        this.dictionaries = dictionaries;
        this.references = references;
        this.ids = ids;
    }

    @Override
    public MetadataKind kind() {
        return MetadataKind.DICTIONARY;
    }

    @Override
    public ApplyUseCase.Result apply(ApplyUseCase.Command cmd) {
        Code code = Definitions.code(cmd.payload(), "code");
        DictionaryItem item;
        if (cmd.mode() == ApplyMode.CREATE) {
            item = Definitions.dictionary(cmd.payload(), ids.next(), dictionaries);
        } else {
            DictionaryItem existing = dictionaries.findByCode(code)
                    .orElseThrow(() -> new NotFoundException("Dictionary not found: " + code.value()));
            item = Definitions.extendDictionary(cmd.payload(), existing, dictionaries);
        }
        DictionaryItem saved = dictionaries.save(item);
        return new ApplyUseCase.Result(saved.code().value(), null, saved.status().name(), null, null);
    }

    @Override
    public ValidateUseCase.Result validate(ValidateUseCase.Command cmd) {
        return KindHandlerSupport.validate(() ->
                Definitions.dictionary(cmd.payload(), UUID.randomUUID(), dictionaries));
    }

    @Override
    public DescribeUseCase.Result describe(DescribeUseCase.Command cmd) {
        Code code = new Code(cmd.code());
        DictionaryItem item = dictionaries.findByCode(code)
                .orElseThrow(() -> new NotFoundException("Dictionary not found: " + code.value()));
        return new DescribeUseCase.Result(MetadataKind.DICTIONARY, item.code().value(), item.name(),
                item.status().name(), null, item.pattern(), List.of(), null, null, null, List.of(),
                List.of(KindHandlerSupport.ref(item)));
    }

    @Override
    public PublishUseCase.Result publish(String code) {
        Code target = new Code(code);
        DictionaryItem item = dictionaries.findByCode(target)
                .orElseThrow(() -> new NotFoundException("Dictionary item not found: " + code));
        DictionaryItem active = dictionaries.save(item.activate());
        return new PublishUseCase.Result(active.code().value(), active.status().name(), null);
    }

    @Override
    public List<SearchUseCase.Hit> search(String query, int limit) {
        List<SearchUseCase.Hit> hits = new ArrayList<>();
        for (DictionaryItem item : dictionaries.search(query, limit)) {
            String summary = KindHandlerSupport.dictionarySummary(item);
            double score = KindHandlerSupport.score(query, item.code().value(), item.name(), summary);
            if (score > 0) {
                hits.add(new SearchUseCase.Hit(MetadataKind.DICTIONARY.name(), item.code().value(), item.name(),
                        summary, item.status().name(),
                        references.countFrom(ReferenceKind.ENTITY, item.code()), score));
            }
        }
        return hits;
    }

    @Override
    public ImpactUseCase.Result impact(ImpactUseCase.Command cmd) {
        Code code = new Code(cmd.code().trim());
        if (dictionaries.findByCode(code).isEmpty()) {
            throw new NotFoundException("Dictionary not found: " + code.value());
        }
        return KindHandlerSupport.impacts(dictionaries.referencesOf(code), cmd.change());
    }
}
