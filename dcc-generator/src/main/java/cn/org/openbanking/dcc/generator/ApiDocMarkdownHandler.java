package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.export.ExportHandler;
import cn.org.openbanking.dcc.app.export.ExportSource;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportType;
import org.springframework.stereotype.Component;

/** Built-in API documentation in Markdown. */
@Component
public final class ApiDocMarkdownHandler implements ExportHandler {

    @Override
    public ExportType type() {
        return ExportType.API_DOC;
    }

    @Override
    public ExportFormat format() {
        return ExportFormat.MARKDOWN;
    }

    @Override
    public RenderedExport render(ExportSource source, String dialectCode) {
        return ExportViews.text("api-doc.md", ExportMarkdown.apiDoc(ExportViews.apiViews(source), source.scope()));
    }
}
