package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import cn.org.openbanking.dcc.generator.dialect.PostgreSqlDialect;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A handler is discovered by the registry; the generator itself never changes. */
class ArtifactFormatRegistryTest {

    private final GeneratorFixture fixture = new GeneratorFixture();
    private final TemplateRenderer templates = new TemplateRenderer();

    @Test
    void registeredHandlerDispatchesWithoutTouchingArtifactGenerator() {
        ArtifactFormatHandler custom = mock(ArtifactFormatHandler.class);
        GeneratedFile sentinel = new GeneratedFile("custom.openapi.json", Format.OPENAPI.mediaType(),
                "{\"custom\":true}");
        when(custom.format()).thenReturn(Format.OPENAPI);
        when(custom.render(any(), any())).thenReturn(sentinel);

        List<ArtifactFormatHandler> handlers = new ArrayList<>(GeneratorFixture.handlers(templates));
        handlers.removeIf(handler -> handler.format() == Format.OPENAPI);
        handlers.add(custom);
        ArtifactGenerator generator = new ArtifactGenerator(new ArtifactFormatRegistry(handlers),
                new PostgreSqlDialect(), List.of(new DdlFormatHandler(templates)));

        assertThat(generator.generate(fixture.input("customers"), Format.OPENAPI)).isEqualTo(sentinel);
        verify(custom).render(any(), any());
        assertThat(generator.generate(fixture.input("customer"), Format.DTO).content())
                .contains("public record Customer");
    }

    @Test
    void duplicateFormatsFailAtRegistryConstruction() {
        ArtifactFormatHandler first = mock(ArtifactFormatHandler.class);
        ArtifactFormatHandler second = mock(ArtifactFormatHandler.class);
        when(first.format()).thenReturn(Format.DDL);
        when(second.format()).thenReturn(Format.DDL);

        assertThatThrownBy(() -> new ArtifactFormatRegistry(List.of(first, second)))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("Duplicate artifact format handler: DDL");
    }

    @Test
    void missingFormatIsValidationFailed() {
        ArtifactGenerator generator = new ArtifactGenerator(
                new ArtifactFormatRegistry(List.of(new DdlFormatHandler(templates))), new PostgreSqlDialect(),
                List.of(new DdlFormatHandler(templates)));

        assertThatThrownBy(() -> generator.generate(fixture.input("customer"), Format.VALIDATION))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("No artifact format handler for VALIDATION");
    }

    @Test
    void registryFormatsDriveGenerateAll() {
        ArtifactGenerator generator = new ArtifactGenerator(
                new ArtifactFormatRegistry(List.of(new DdlFormatHandler(templates))), new PostgreSqlDialect(),
                List.of(new DdlFormatHandler(templates)));

        assertThat(generator.generateAll(fixture.input("customer"))).hasSize(1);
    }
}
