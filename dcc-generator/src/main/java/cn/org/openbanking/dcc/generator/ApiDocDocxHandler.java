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

    private final ExportDocuments documents;

    public ApiDocDocxHandler(OfficeDocumentFactory factory) {
        this.documents = new ExportDocuments(factory);
    }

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
        return documents.apiDoc(ExportViews.apiViews(source), source.scope());
    }
}
