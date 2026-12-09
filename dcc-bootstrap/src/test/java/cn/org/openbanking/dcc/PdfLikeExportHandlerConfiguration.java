package cn.org.openbanking.dcc;

import cn.org.openbanking.dcc.app.export.ExportHandler;
import cn.org.openbanking.dcc.app.export.ExportSource;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportType;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import java.nio.charset.StandardCharsets;

/**
 * Test-only export extension: the enum has no PDF constant, so this handler occupies an unused
 * (DICTIONARY, MARKDOWN) slot and emits PDF-like bytes. No production code is touched.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PdfLikeExportHandlerConfiguration {

    @Bean
    ExportHandler pdfLikeDictionaryHandler() {
        return new ExportHandler() {
            @Override
            public ExportType type() {
                return ExportType.DICTIONARY;
            }

            @Override
            public ExportFormat format() {
                return ExportFormat.MARKDOWN;
            }

            @Override
            public RenderedExport render(ExportSource source, String dialectCode) {
                String pdf = "%PDF-1.4\n% test-only handler, items=" + source.dictionaries().size() + "\n%%EOF\n";
                return new RenderedExport("dictionary.pdf", pdf.getBytes(StandardCharsets.UTF_8));
            }
        };
    }
}
