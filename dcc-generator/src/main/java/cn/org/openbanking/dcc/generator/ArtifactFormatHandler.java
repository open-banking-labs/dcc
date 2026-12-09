package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.export.SqlDialect;

/** Rendering extension point for one artifact format. One bean per Format. */
public interface ArtifactFormatHandler {

    Format format();

    GeneratedFile render(GenerationInput input, SqlDialect dialect);
}
