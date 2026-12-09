package cn.org.openbanking.dcc.app.kind;

import cn.org.openbanking.dcc.app.impact.ImpactUseCase;

/** Reference-impact capability contributed by one metadata kind. */
public interface ImpactKindHandler extends MetadataKindHandler {
    ImpactUseCase.Result impact(ImpactUseCase.Command cmd);
}
