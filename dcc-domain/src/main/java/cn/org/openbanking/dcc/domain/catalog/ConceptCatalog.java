package cn.org.openbanking.dcc.domain.catalog;

import cn.org.openbanking.dcc.domain.shared.Code;

import java.util.List;
import java.util.Optional;

/** Read-only ports used by Concept invariants; implemented outside the domain layer. */
public interface ConceptCatalog {

    Optional<Concept> findByCode(Code code);

    /** Aliases are matched case-insensitively (already trimmed/normalized by Concept). */
    Optional<Concept> findByAlias(String normalizedAlias);

    List<Reference> referencesOf(Code conceptCode);
}
