package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

/** An entity does not have exactly one identity field. */
public final class IdentityAmbiguousException extends DomainException {

    public IdentityAmbiguousException(String message) {
        super(ErrorCode.IDENTITY_AMBIGUOUS, message);
    }
}
