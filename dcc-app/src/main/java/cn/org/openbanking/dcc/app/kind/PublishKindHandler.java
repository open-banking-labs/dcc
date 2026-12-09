package cn.org.openbanking.dcc.app.kind;

import cn.org.openbanking.dcc.app.publish.PublishUseCase;

/** Activation capability contributed by one metadata kind. */
public interface PublishKindHandler extends MetadataKindHandler {
    PublishUseCase.Result publish(String code);
}
