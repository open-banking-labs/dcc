package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.generator.dialect.PostgreSqlDialect;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Default strategies keep TypeMapping's output; an injected strategy replaces it. */
class TypeStrategyTest {

    private final GeneratorFixture fixture = new GeneratorFixture();
    private final TemplateRenderer templates = new TemplateRenderer();
    private final DefaultJavaTypeStrategy javaTypes = new DefaultJavaTypeStrategy();
    private final DefaultOpenApiTypeStrategy openApiTypes = new DefaultOpenApiTypeStrategy();

    @Test
    void defaultsKeepTheStaticFacadeResults() {
        assertThat(TypeMapping.java(DataType.STRING)).isEqualTo("String");
        assertThat(javaTypes.type(DataType.STRING)).isEqualTo(TypeMapping.java(DataType.STRING));
        assertThat(javaTypes.format(DataType.STRING)).isNull();
        assertThat(openApiTypes.type(DataType.UUID)).isEqualTo(TypeMapping.openApi(DataType.UUID));
        assertThat(openApiTypes.format(DataType.UUID)).isEqualTo(TypeMapping.openApiFormat(DataType.UUID));
        assertThat(openApiTypes.format(DataType.STRING)).isNull();
    }

    @Test
    void customJavaStrategyOverridesStringWithoutChangingTheFacade() {
        JavaTypeStrategy custom = new JavaTypeStrategy() {
            @Override
            public String type(DataType type) {
                return type == DataType.STRING ? "CustomText" : javaTypes.type(type);
            }

            @Override
            public String format(DataType type) {
                return javaTypes.format(type);
            }
        };
        ArtifactGenerator generator = new ArtifactGenerator(
                new ArtifactFormatRegistry(GeneratorFixture.handlers(templates, custom, openApiTypes)),
                new PostgreSqlDialect(), List.of(new DdlFormatHandler(templates)));

        String dto = generator.generate(fixture.input("customer"), Format.DTO).content();
        assertThat(dto).contains("CustomText mobile", "CustomText label").doesNotContain("String mobile");
        assertThat(TypeMapping.java(DataType.STRING)).isEqualTo("String");
    }
}
