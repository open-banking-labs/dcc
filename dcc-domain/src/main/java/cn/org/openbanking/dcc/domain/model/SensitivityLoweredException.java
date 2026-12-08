package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

import java.util.Map;

/** Field sensitivity is lower than the referenced dictionary item. */
public final class SensitivityLoweredException extends DomainException {

    public SensitivityLoweredException(String message, String violation) {
        super(ErrorCode.SENSITIVITY_LOWERED, message, Map.of("violation", violation));
    }
}
