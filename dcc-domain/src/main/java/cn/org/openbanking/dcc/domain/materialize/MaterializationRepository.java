package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.shared.Code;

/** Read-only port used to enforce target uniqueness; implemented outside the domain layer. */
@FunctionalInterface
public interface MaterializationRepository {

    boolean exists(Code applicationCode, TargetKind targetKind, String targetName);
}
