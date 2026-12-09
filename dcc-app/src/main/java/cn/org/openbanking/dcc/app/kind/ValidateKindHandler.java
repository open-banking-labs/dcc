package cn.org.openbanking.dcc.app.kind;

import cn.org.openbanking.dcc.app.entity.ValidateUseCase;

/** Validation capability contributed by one metadata kind. */
public interface ValidateKindHandler extends MetadataKindHandler {
    ValidateUseCase.Result validate(ValidateUseCase.Command cmd);
}
