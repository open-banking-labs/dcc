package cn.org.openbanking.dcc.app.export;

import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportScope;

/** Outbound port implemented by dcc-generator; returns the file name and its bytes. */
public interface ExportRenderer {

    RenderedExport renderApiDoc(ExportScope scope, ExportFormat format);

    RenderedExport renderDictionary(ExportScope scope);

    /** Resolves the stored dialect code through the registry; no enum travels through app. */
    RenderedExport renderDdl(ExportScope scope, String dialectCode);
}
