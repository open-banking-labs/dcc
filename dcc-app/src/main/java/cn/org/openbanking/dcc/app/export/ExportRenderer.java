package cn.org.openbanking.dcc.app.export;

import cn.org.openbanking.dcc.domain.export.ExportDialect;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportScope;

/** Outbound port implemented by dcc-generator; returns the file name and its bytes. */
public interface ExportRenderer {

    RenderedExport renderApiDoc(ExportScope scope, ExportFormat format);

    RenderedExport renderDictionary(ExportScope scope);

    RenderedExport renderDdl(ExportScope scope, ExportDialect dialect);
}
