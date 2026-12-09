package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.export.ExportHandler;
import cn.org.openbanking.dcc.app.export.ExportSource;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportType;
import org.springframework.stereotype.Component;

/** Built-in dictionary workbook. */
@Component
public final class DictionaryXlsxHandler implements ExportHandler {

    private final ExportDocuments documents;

    public DictionaryXlsxHandler(OfficeDocumentFactory factory) {
        this.documents = new ExportDocuments(factory);
    }

    @Override
    public ExportType type() {
        return ExportType.DICTIONARY;
    }

    @Override
    public ExportFormat format() {
        return ExportFormat.XLSX;
    }

    @Override
    public RenderedExport render(ExportSource source, String dialectCode) {
        return documents.dictionary(source.dictionaries());
    }
}
