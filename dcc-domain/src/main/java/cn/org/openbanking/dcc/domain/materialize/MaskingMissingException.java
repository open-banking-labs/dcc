package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

import java.util.Map;

/** A confidential field is mapped without a masking policy. */
public final class MaskingMissingException extends DomainException {

    public MaskingMissingException(String fieldCode) {
        super(ErrorCode.MASKING_MISSING, "Confidential field requires masking: " + fieldCode,
                Map.of("fieldCode", fieldCode));
    }
}
