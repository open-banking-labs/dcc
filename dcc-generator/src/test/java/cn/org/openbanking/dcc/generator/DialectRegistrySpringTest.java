package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.export.DialectRegistry;
import cn.org.openbanking.dcc.domain.export.SqlDialect;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** ADR-0011: a third party can contribute a dialect as one bean without touching core code. */
class DialectRegistrySpringTest {

    private final GeneratorFixture fixture = new GeneratorFixture();

    @Test
    void fakeDialectRegisteredAsABeanIsReadyForRendering() {
        new ApplicationContextRunner().withUserConfiguration(FakeDialectConfiguration.class).run(context -> {
            assertThat(context).hasNotFailed();
            DialectRegistry registry = context.getBean(DialectRegistry.class);
            assertThat(registry.all()).extracting(SqlDialect::code).containsExactly("FAKE");

            SqlDialect fake = registry.require("fake");
            String ddl = GeneratorFixture.generator().generateDdl(fixture.input("customer"), fake).content();
            assertThat(ddl).contains("CREATE TABLE [crm].[customer] (")
                    .contains("  [id] fake_uuid NOT NULL,", "  [mobile] fake_string NOT NULL,")
                    .contains(") ENGINE=FAKE;");
        });
    }

    @Test
    void duplicateCodesFailWhenTheContextStarts() {
        new ApplicationContextRunner().withUserConfiguration(DuplicateConfiguration.class).run(context ->
                assertThat(context.getStartupFailure())
                        .isNotNull()
                        .hasMessageContaining("Duplicate SqlDialect code: FAKE"));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeDialectConfiguration {

        @Bean
        SqlDialect fakeDialect() {
            return new FakeDialect();
        }

        @Bean
        DialectRegistry dialectRegistry(List<SqlDialect> dialects) {
            return new DialectRegistry(dialects);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DuplicateConfiguration {

        @Bean
        SqlDialect first() {
            return new FakeDialect();
        }

        @Bean(name = "secondFake")
        SqlDialect second() {
            return new FakeDialect();
        }

        @Bean
        DialectRegistry dialectRegistry(List<SqlDialect> dialects) {
            return new DialectRegistry(dialects);
        }
    }
}
