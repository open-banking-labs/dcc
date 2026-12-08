package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;

import java.util.Optional;

/** Read-only upstream lookups required by L2 invariants; implemented outside the domain layer. */
public interface ModelReferences {

    Optional<LifecycleStatus> conceptStatus(Code conceptCode);

    Optional<DictionaryConstraint> dictionary(Code dictionaryCode);

    Optional<EntityView> entity(Code entityCode);
}
