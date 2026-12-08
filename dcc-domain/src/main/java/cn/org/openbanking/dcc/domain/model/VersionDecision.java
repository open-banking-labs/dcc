package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.SemVer;

/** Result of planning an entity change; BREAKING carries the unchanged entity until approval. */
public record VersionDecision(ChangeKind kind, LogicalEntity entity, SemVer version, boolean approvalRequired) {
}
