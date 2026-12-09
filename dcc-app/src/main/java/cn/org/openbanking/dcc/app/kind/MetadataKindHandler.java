package cn.org.openbanking.dcc.app.kind;

import cn.org.openbanking.dcc.app.MetadataKind;

/** A handler declares the single metadata kind it serves. */
public interface MetadataKindHandler {
    MetadataKind kind();
}
