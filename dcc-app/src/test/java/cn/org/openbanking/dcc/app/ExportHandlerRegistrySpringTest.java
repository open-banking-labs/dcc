package cn.org.openbanking.dcc.app;

import cn.org.openbanking.dcc.app.export.ExportHandler;
import cn.org.openbanking.dcc.app.export.ExportHandlerRegistry;
import cn.org.openbanking.dcc.app.export.ExportSource;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportType;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Registration is checked at context startup, not lazily on the first export. */
class ExportHandlerRegistrySpringTest {

    @Test
    void duplicateHandlersFailTheContext() {
        new ApplicationContextRunner().withUserConfiguration(DuplicateConfiguration.class).run(context ->
                assertThat(context.getStartupFailure())
                        .isNotNull()
                        .hasMessageContaining("Duplicate export handler: API_DOC/MARKDOWN"));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DuplicateConfiguration {

        @Bean
        ExportHandler first() {
            return handler();
        }

        @Bean
        ExportHandler second() {
            return handler();
        }

        @Bean
        ExportHandlerRegistry exportHandlerRegistry(List<ExportHandler> handlers) {
            return new ExportHandlerRegistry(handlers);
        }

        private static ExportHandler handler() {
            return new ExportHandler() {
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
                    return new RenderedExport("a.txt", "a".getBytes(StandardCharsets.UTF_8));
                }
            };
        }
    }
}
