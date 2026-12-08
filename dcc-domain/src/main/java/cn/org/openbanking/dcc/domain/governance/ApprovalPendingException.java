package cn.org.openbanking.dcc.domain.governance;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

/** Raised when a change request is not in PENDING state. */
public final class ApprovalPendingException extends DomainException {

    public ApprovalPendingException(String message) {
        super(ErrorCode.APPROVAL_PENDING, message);
    }
}
