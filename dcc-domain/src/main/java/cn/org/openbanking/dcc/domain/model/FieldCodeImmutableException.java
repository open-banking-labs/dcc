package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

import java.util.Map;

/** A published field code cannot be renamed or removed. */
public final class FieldCodeImmutableException extends DomainException {

    public FieldCodeImmutableException(String message, String fieldCode) {
        super(ErrorCode.FIELD_CODE_IMMUTABLE, message, Map.of("fieldCode", fieldCode));
    }
}
