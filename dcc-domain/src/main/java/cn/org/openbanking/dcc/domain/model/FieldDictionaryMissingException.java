package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

/** A field has neither a dictionary code nor an inline type. */
public final class FieldDictionaryMissingException extends DomainException {

    public FieldDictionaryMissingException(String message) {
        super(ErrorCode.FIELD_DICTIONARY_MISSING, message);
    }
}
