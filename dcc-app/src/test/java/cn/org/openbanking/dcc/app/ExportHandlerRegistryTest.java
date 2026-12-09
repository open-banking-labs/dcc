package cn.org.openbanking.dcc.app;

import cn.org.openbanking.dcc.app.export.ExportHandler;
import cn.org.openbanking.dcc.app.export.ExportHandlerRegistry;
import cn.org.openbanking.dcc.app.export.RenderedExport;
import cn.org.openbanking.dcc.app.export.ExportSource;
import cn.org.openbanking.dcc.domain.export.ExportFormat;
import cn.org.openbanking.dcc.domain.export.ExportType;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The registry owns capability discovery and validation; handlers are the only extension point. */
class ExportHandlerRegistryTest {

    @Test
    void aggregatesTypesAndFormatsFromRegisteredHandlers() {
        ExportHandlerRegistry registry = new ExportHandlerRegistry(List.of(
                handler(ExportType.DDL, ExportFormat.SQL),
                handler(ExportType.API_DOC, ExportFormat.DOCX),
                handler(ExportType.API_DOC, ExportFormat.MARKDOWN)));

        assertThat(registry.types()).containsExactly(ExportType.API_DOC, ExportType.DDL);
        assertThat(registry.formats()).containsExactly(ExportFormat.MARKDOWN, ExportFormat.DOCX, ExportFormat.SQL);
        assertThat(registry.formats(ExportType.API_DOC))
                .containsExactly(ExportFormat.MARKDOWN, ExportFormat.DOCX);
        assertThat(registry.formats(ExportType.DICTIONARY)).isEmpty();
        assertThat(registry.require(ExportType.API_DOC, ExportFormat.DOCX).type()).isEqualTo(ExportType.API_DOC);
    }

    @Test
    void duplicateTypeAndFormatFailsAtConstruction() {
        assertThatThrownBy(() -> new ExportHandlerRegistry(List.of(
                handler(ExportType.API_DOC, ExportFormat.MARKDOWN),
                handler(ExportType.API_DOC, ExportFormat.MARKDOWN))))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("Duplicate export handler")
                .extracting(error -> ((DomainException) error).errorCode())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void requireUnknownPairIsValidationFailed() {
        ExportHandlerRegistry registry = new ExportHandlerRegistry(List.of(
                handler(ExportType.DDL, ExportFormat.SQL)));

        assertThatThrownBy(() -> registry.require(ExportType.API_DOC, ExportFormat.SQL))
                .isInstanceOf(ValidationFailedException.class)
                .extracting(error -> ((DomainException) error).errorCode())
                .isEqualTo(ErrorCode.VALIDATION_FAILED);
    }

    private static ExportHandler handler(ExportType type, ExportFormat format) {
        return new ExportHandler() {
            @Override
            public ExportType type() {
                return type;
            }

            @Override
            public ExportFormat format() {
                return format;
            }

            @Override
            public RenderedExport render(ExportSource source, String dialectCode) {
                return new RenderedExport("handler.txt", "ok".getBytes(StandardCharsets.UTF_8));
            }
        };
    }
}
