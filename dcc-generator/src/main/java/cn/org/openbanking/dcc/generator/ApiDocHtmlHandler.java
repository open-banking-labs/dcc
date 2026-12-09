package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.app.export.ExportHandler;
import cn.org.openbanking.dcc.app.export.ExportSource;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportType;
import org.springframework.stereotype.Component;

/** Built-in API documentation in HTML, derived from the same Markdown as the Markdown handler. */
@Component
public final class ApiDocHtmlHandler implements ExportHandler {

    @Override
    public ExportType type() {
        return ExportType.API_DOC;
    }

    @Override
    public ExportFormat format() {
        return ExportFormat.HTML;
    }

    @Override
    public RenderedExport render(ExportSource source, String dialectCode) {
        String markdown = ExportMarkdown.apiDoc(ExportViews.apiViews(source), source.scope());
        return ExportViews.text("api-doc.html", ExportMarkdown.html(markdown));
    }
}
