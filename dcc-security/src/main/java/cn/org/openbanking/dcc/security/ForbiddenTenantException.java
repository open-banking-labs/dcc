package cn.org.openbanking.dcc.security;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

/** A JWT that cannot identify a tenant is not allowed to read tenant-scoped data. */
final class ForbiddenTenantException extends DomainException {

    ForbiddenTenantException(String message) {
        super(ErrorCode.FORBIDDEN, message);
    }
}
