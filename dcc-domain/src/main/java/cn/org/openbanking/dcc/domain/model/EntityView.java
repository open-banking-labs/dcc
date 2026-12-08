package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.SemVer;

/** Minimal upstream entity view used for inheritance validation. */
public record EntityView(Code code, Code extendsCode, SemVer version, LifecycleStatus status) {
}
