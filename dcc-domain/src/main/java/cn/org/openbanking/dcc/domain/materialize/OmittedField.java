package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;

/** A required field deliberately left unmapped, with a mandatory reason. */
public record OmittedField(Code fieldCode, String reason) {

    public OmittedField {
        if (fieldCode == null) {
            throw new ValidationFailedException("fieldCode is required", "fieldCode");
        }
        if (reason == null || reason.isBlank()) {
            throw new ValidationFailedException("Omission reason is required", "reason");
        }
    }
}
