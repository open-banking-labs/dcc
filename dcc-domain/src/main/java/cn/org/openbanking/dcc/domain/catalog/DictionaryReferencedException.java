package cn.org.openbanking.dcc.domain.catalog;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

import java.util.List;
import java.util.Map;

/** The dictionary item is still referenced and cannot be deprecated/deleted. */
public final class DictionaryReferencedException extends DomainException {

    public DictionaryReferencedException(String message, List<Reference> references) {
        super(ErrorCode.DICTIONARY_REFERENCED, message, Map.of("references", List.copyOf(references)));
    }
}
