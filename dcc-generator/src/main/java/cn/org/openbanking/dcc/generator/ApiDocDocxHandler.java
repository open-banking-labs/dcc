package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.export.ExportHandler;
import cn.org.openbanking.dcc.app.export.ExportSource;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportType;
import org.springframework.stereotype.Component;

/** Built-in API documentation in DOCX. */
@Component
public final class ApiDocDocxHandler implements ExportHandler {

    @Override
    public ExportType type() {
        return ExportType.API_DOC;
    }

    @Override
    public ExportFormat format() {
        return ExportFormat.DOCX;
    }

    @Override
    public RenderedExport render(ExportSource source, String dialectCode) {
        return ExportDocuments.apiDoc(ExportViews.apiViews(source), source.scope());
    }
}
