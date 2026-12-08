package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

import java.util.Map;

/** A target constraint is narrower than the upstream entity field constraint. */
public final class TargetTypeNarrowedException extends DomainException {

    public TargetTypeNarrowedException(String fieldCode, String constraint) {
        super(ErrorCode.TARGET_TYPE_NARROWED, "Target constraint is narrower than field: " + fieldCode,
                Map.of("fieldCode", fieldCode, "constraint", constraint));
    }
}
