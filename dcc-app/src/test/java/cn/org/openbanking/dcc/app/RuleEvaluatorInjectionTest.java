package cn.org.openbanking.dcc.app;

import cn.org.openbanking.dcc.app.entity.ValidateUseCase;
import cn.org.openbanking.dcc.app.governance.RuleEvaluator;
import cn.org.openbanking.dcc.app.support.AppFixture;
import cn.org.openbanking.dcc.domain.governance.QualityRuleRepository;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The evaluator is injected; a test can replace it with a stub instead of newing a real one. */
class RuleEvaluatorInjectionTest {

    private final AppFixture fixture = new AppFixture();

    @Test
    void validateCallsTheInjectedEvaluatorStub() {
        RuleEvaluator evaluator = mock(RuleEvaluator.class);
        QualityRuleRepository rules = mock(QualityRuleRepository.class);
        when(rules.findAll()).thenReturn(List.of());
        ValidateUseCase useCase = new ValidateUseCase(fixture.concepts, fixture.dictionaries, fixture.entities,
                rules, evaluator);

        ValidateUseCase.Result result = useCase.execute(new ValidateUseCase.Command(MetadataKind.ENTITY,
                Map.of("code", "customer.stub", "conceptCode", "customer",
                        "fields", List.of(Map.of("code", "customer.stub.id", "name", "标识",
                                "dictionaryCode", "basic.uuid", "required", true, "identity", true,
                                "sensitivity", "INTERNAL"))), null));

        assertThat(result.valid()).isTrue();
        verify(evaluator).evaluate(any(LogicalEntity.class), eq(List.of()), anyMap(), anyMap());
    }
}
