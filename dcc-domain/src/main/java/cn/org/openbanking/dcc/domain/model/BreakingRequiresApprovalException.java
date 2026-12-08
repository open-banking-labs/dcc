package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

import java.util.Map;

/** A breaking change was attempted before its ChangeRequest was approved. */
public final class BreakingRequiresApprovalException extends DomainException {

    public BreakingRequiresApprovalException(String message, ChangeRequestProposal proposal) {
        super(ErrorCode.BREAKING_REQUIRES_APPROVAL, message, Map.of("proposal", proposal));
    }
}
