package cn.org.openbanking.dcc.app.kind;

import cn.org.openbanking.dcc.app.concept.ApplyUseCase;

/** Write capability contributed by one metadata kind. */
public interface ApplyKindHandler extends MetadataKindHandler {
    ApplyUseCase.Result apply(ApplyUseCase.Command cmd);
}
