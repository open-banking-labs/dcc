package cn.org.openbanking.dcc.domain.governance;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class QualityRuleTest {

    @Test
    void derivesAStableCodeAndKeepsParamsImmutable() {
        QualityRule rule = QualityRule.create(UUID.randomUUID(), RuleScope.FIELD, new Code("customer.mobile"),
                RuleType.LENGTH, RuleSeverity.ERROR, Map.of("max", 32));

        assertThat(rule.code().value()).isEqualTo("field.customer.mobile.length");
        assertThat(rule.params()).containsEntry("max", 32);
        assertThat(rule.expression()).contains("max=32");
        assertThatThrownBy(() -> rule.params().put("max", 64)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void acceptsAnExplicitCodeThatMatchesTheContractPattern() {
        QualityRule rule = QualityRule.create(UUID.randomUUID(), new Code("rule.mobile.length"), RuleScope.FIELD,
                new Code("customer.mobile"), RuleType.LENGTH, RuleSeverity.WARN, Map.of("min", 1, "max", 32));

        assertThat(rule.code().value()).isEqualTo("rule.mobile.length");
        assertThat(rule.intParam(32, "max", "maxLength")).isEqualTo(32);
    }

    @Test
    void rejectsParamsThatCannotBeEvaluated() {
        Code target = new Code("customer.mobile");

        assertThatThrownBy(() -> QualityRule.create(UUID.randomUUID(), RuleScope.FIELD, target,
                RuleType.LENGTH, RuleSeverity.ERROR, Map.of()))
                .isInstanceOf(ValidationFailedException.class);
        assertThatThrownBy(() -> QualityRule.create(UUID.randomUUID(), RuleScope.FIELD, target,
                RuleType.RANGE, RuleSeverity.ERROR, Map.of("min", 10)))
                .isInstanceOf(ValidationFailedException.class);
        assertThatThrownBy(() -> QualityRule.create(UUID.randomUUID(), RuleScope.FIELD, target,
                RuleType.RANGE, RuleSeverity.ERROR, Map.of("min", 20, "max", 10)))
                .isInstanceOf(ValidationFailedException.class);
    }
}
