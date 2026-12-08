package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

import java.util.Map;

/** A field constraint is looser than the upstream dictionary constraint. */
public final class ConstraintLooserException extends DomainException {

    public ConstraintLooserException(String message, String violation) {
        super(ErrorCode.CONSTRAINT_LOOSER, message, Map.of("violation", violation));
    }
}
