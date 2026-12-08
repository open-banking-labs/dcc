package cn.org.openbanking.dcc.domain.model;

/** Decision callback for a generated ChangeRequest. */
@FunctionalInterface
public interface ChangeRequestApproval {
    boolean isApproved(ChangeRequestProposal proposal);
}
