package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.export.SqlDialect;

/** DDL-specific rendering seam, independent of how the DDL handler is registered. */
public interface DdlRenderer {

    GeneratedFile render(GenerationInput input, SqlDialect dialect, String partitionClause);

    ArtifactFormatHandler handler();
}
