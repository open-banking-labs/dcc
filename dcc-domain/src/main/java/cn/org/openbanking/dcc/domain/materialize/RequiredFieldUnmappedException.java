package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

import java.util.Map;

/** A required or identity field has neither a mapping nor a valid omission. */
public final class RequiredFieldUnmappedException extends DomainException {

    public RequiredFieldUnmappedException(String message, String fieldCode) {
        super(ErrorCode.REQUIRED_FIELD_UNMAPPED, message, Map.of("fieldCode", fieldCode));
    }
}
