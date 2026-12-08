package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

import java.util.Map;

/** The (application, kind, target name) triple is already materialized. */
public final class TargetDuplicateException extends DomainException {

    public TargetDuplicateException(Code applicationCode, TargetKind targetKind, String targetName) {
        super(ErrorCode.TARGET_DUPLICATE, "Target already materialized: " + applicationCode.value()
                        + "/" + targetKind + "/" + targetName,
                Map.of("applicationCode", applicationCode.value(), "targetKind", targetKind.name(),
                        "targetName", targetName));
    }
}
