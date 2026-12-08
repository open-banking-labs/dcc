package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/** Test double for the upstream lookups used by L2 validation. */
final class InMemoryModelReferences implements ModelReferences {

    private final Map<String, LifecycleStatus> concepts = new LinkedHashMap<>();
    private final Map<String, DictionaryConstraint> dictionaries = new LinkedHashMap<>();
    private final Map<String, EntityView> entities = new LinkedHashMap<>();

    void concept(Code code, LifecycleStatus status) {
        concepts.put(code.value(), status);
    }

    void dictionary(DictionaryConstraint constraint) {
        dictionaries.put(constraint.code().value(), constraint);
    }

    void entity(LogicalEntity entity) {
        entities.put(entity.code().value(),
                new EntityView(entity.code(), entity.extendsCode().orElse(null), entity.version(), entity.status()));
    }

    @Override
    public Optional<LifecycleStatus> conceptStatus(Code conceptCode) {
        return Optional.ofNullable(concepts.get(conceptCode.value()));
    }

    @Override
    public Optional<DictionaryConstraint> dictionary(Code dictionaryCode) {
        return Optional.ofNullable(dictionaries.get(dictionaryCode.value()));
    }

    @Override
    public Optional<EntityView> entity(Code entityCode) {
        return Optional.ofNullable(entities.get(entityCode.value()));
    }
}
