package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

import java.util.Map;

/** Identity field is optional or derived; see IDENTITY_FIELD_INVALID. */
public final class IdentityFieldInvalidException extends DomainException {

    public IdentityFieldInvalidException(String message, String path) {
        super(ErrorCode.IDENTITY_FIELD_INVALID, message, Map.of("path", path));
    }
}
