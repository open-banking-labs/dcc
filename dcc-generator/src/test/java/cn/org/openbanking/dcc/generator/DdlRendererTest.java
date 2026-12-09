package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.generator.dialect.PostgreSqlDialect;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The DDL renderer is an injected extension point; ArtifactGenerator needs no concrete type. */
class DdlRendererTest {

    private final GeneratorFixture fixture = new GeneratorFixture();

    @Test
    void customDdlRendererReplacesTheDefaultWithoutChangingArtifactGenerator() {
        ArtifactFormatHandler handler = mock(ArtifactFormatHandler.class);
        GeneratedFile sentinel = new GeneratedFile("custom.sql", Format.DDL.mediaType(), "-- custom renderer");
        when(handler.format()).thenReturn(Format.DDL);
        when(handler.render(any(), any())).thenReturn(sentinel);

        DdlRenderer renderer = mock(DdlRenderer.class);
        when(renderer.handler()).thenReturn(handler);
        when(renderer.render(any(), any(), any())).thenReturn(sentinel);

        ArtifactGenerator generator = new ArtifactGenerator(
                new ArtifactFormatRegistry(List.of(handler)), new PostgreSqlDialect(), List.of(renderer));
        GenerationInput input = fixture.input("customers");
        SqlDialect dialect = new PostgreSqlDialect();
        String clause = "PARTITION BY RANGE (\"id\")";

        assertThat(generator.generateDdl(input, dialect, clause)).isEqualTo(sentinel);
        verify(renderer).render(input, dialect, clause);
        assertThat(generator.generate(input, Format.DDL)).isEqualTo(sentinel);
    }

    @Test
    void defaultDdlRendererKeepsTheExistingOutput() {
        ArtifactGenerator generator = GeneratorFixture.generator();

        String ddl = generator.generateDdl(fixture.input("customer")).content();

        assertThat(ddl).isEqualTo(generator.generate(fixture.input("customer"), Format.DDL).content())
                .contains("CREATE TABLE \"crm\".\"customer\" (", "generated from model@sha256:");
    }
}
