package cn.org.openbanking.dcc.domain.platform;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

/** A tenant has reached its plan's hard entity limit. */
public final class QuotaExceededException extends DomainException {

    public QuotaExceededException(String message) {
        super(ErrorCode.QUOTA_EXCEEDED, message);
    }
}
