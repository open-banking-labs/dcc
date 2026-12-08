package cn.org.openbanking.dcc.domain.catalog;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

import java.util.List;
import java.util.Map;

/** The concept is referenced by a LogicalEntity and cannot be deprecated/deleted. */
public final class ConceptReferencedException extends DomainException {

    public ConceptReferencedException(String message, List<Reference> references) {
        super(ErrorCode.CONCEPT_REFERENCED, message, Map.of("references", List.copyOf(references)));
    }
}
