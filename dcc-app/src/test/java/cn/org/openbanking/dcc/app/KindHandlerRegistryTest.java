package cn.org.openbanking.dcc.app;

import cn.org.openbanking.dcc.app.entity.ValidateUseCase;
import cn.org.openbanking.dcc.app.kind.HandlerRegistry;
import cn.org.openbanking.dcc.app.kind.KindRegistries;
import cn.org.openbanking.dcc.app.kind.ValidateKindHandler;
import cn.org.openbanking.dcc.app.support.AppFixture;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A new kind handler only needs registration; no use case code changes. */
class KindHandlerRegistryTest {

    private final AppFixture fixture = new AppFixture();

    @Test
    void replacementHandlerIsDispatchedByTheUnchangedUseCase() {
        HandlerRegistry<ValidateKindHandler> defaults =
                KindRegistries.of(fixture.concepts, fixture.dictionaries, fixture.entities, null, null, null,
                        null, null, null, null).validate();
        ValidateUseCase useCase = new ValidateUseCase(new HandlerRegistry<>(List.of(
                new FakeValidateHandler(), defaults.require(MetadataKind.DICTIONARY),
                defaults.require(MetadataKind.ENTITY))));

        ValidateUseCase.Result result = useCase.execute(
                new ValidateUseCase.Command(MetadataKind.CONCEPT, Map.of("anything", "goes"), null));

        assertThat(result.violations()).extracting(ValidateUseCase.Violation::message)
                .containsExactly("handled by the replacement handler");
    }

    @Test
    void duplicateKindRegistrationFails() {
        FakeValidateHandler handler = new FakeValidateHandler();

        assertThatThrownBy(() -> new HandlerRegistry<>(List.of(handler, handler)))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("Duplicate kind handler: CONCEPT")
                .satisfies(error -> assertThat(((DomainException) error).code()).isEqualTo("VALIDATION_FAILED"));
    }

    @Test
    void missingKindFailsWithSupportedKindsInDetails() {
        HandlerRegistry<ValidateKindHandler> registry = new HandlerRegistry<>(List.of(new FakeValidateHandler()));

        assertThatThrownBy(() -> new ValidateUseCase(registry).execute(
                new ValidateUseCase.Command(MetadataKind.ENTITY, Map.of(), null)))
                .isInstanceOf(ValidationFailedException.class)
                .satisfies(error -> assertThat(((DomainException) error).details())
                        .containsEntry("supportedKinds", List.of("CONCEPT")));
    }

    @Test
    void duplicateHandlersFailTheSpringContext() {
        new ApplicationContextRunner().withUserConfiguration(DuplicateConfiguration.class).run(context ->
                assertThat(context.getStartupFailure())
                        .isNotNull()
                        .hasMessageContaining("Duplicate kind handler: CONCEPT"));
    }

    private static final class FakeValidateHandler implements ValidateKindHandler {

        @Override
        public MetadataKind kind() {
            return MetadataKind.CONCEPT;
        }

        @Override
        public ValidateUseCase.Result validate(ValidateUseCase.Command cmd) {
            return new ValidateUseCase.Result(false, null,
                    List.of(new ValidateUseCase.Violation("FAKE", "payload",
                            "handled by the replacement handler", "none")), List.of());
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class DuplicateConfiguration {

        @Bean
        ValidateKindHandler first() {
            return new FakeValidateHandler();
        }

        @Bean
        ValidateKindHandler second() {
            return new FakeValidateHandler();
        }

        @Bean
        HandlerRegistry<ValidateKindHandler> validateKindRegistry(List<ValidateKindHandler> handlers) {
            return new HandlerRegistry<>(handlers);
        }
    }
}
