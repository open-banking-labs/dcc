package cn.org.openbanking.dcc.app.kind;

import cn.org.openbanking.dcc.app.dictionary.DescribeUseCase;

/** Read capability contributed by one metadata kind. */
public interface DescribeKindHandler extends MetadataKindHandler {
    DescribeUseCase.Result describe(DescribeUseCase.Command cmd);
}
