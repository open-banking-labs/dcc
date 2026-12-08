package cn.org.openbanking.dcc.domain.governance;

import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.model.DictionaryConstraint;
import cn.org.openbanking.dcc.domain.model.EntityView;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.model.ModelReferences;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class RuleEvaluatorTest {

    private final RuleEvaluator evaluator = new RuleEvaluator();

    @Test
    void errorLengthViolationThrowsValidationFailedWithRuleCodeAndField() {
        QualityRule rule = rule(RuleType.LENGTH, RuleSeverity.ERROR, Map.of("max", 32));

        ValidationFailedException error = catchThrowableOfType(() -> evaluator.evaluate(entity(), List.of(rule),
                dictionaries(), Map.of()), ValidationFailedException.class);

        assertThat(error).isNotNull();
        assertThat(error.code()).isEqualTo("VALIDATION_FAILED");
        Object reported = error.details().get("violations");
        assertThat(reported).isInstanceOf(List.class);
        @SuppressWarnings("unchecked")
        Map<String, Object> violation = (Map<String, Object>) ((List<?>) reported).get(0);
        assertThat(violation).containsEntry("code", rule.code().value())
                .containsEntry("field", "customer.mobile")
                .containsEntry("severity", "ERROR");
    }

    @Test
    void warningViolationsAreReturnedWithoutBlocking() {
        QualityRule rule = rule(RuleType.LENGTH, RuleSeverity.WARN, Map.of("max", 32));

        List<RuleViolation> warnings = evaluator.evaluate(entity(), List.of(rule), dictionaries(), Map.of());

        assertThat(warnings).extracting(RuleViolation::severity).containsExactly("WARN");
        assertThat(warnings).extracting(RuleViolation::field).containsExactly("customer.mobile");
    }

    @Test
    void maskCoverageIsCheckedAgainstTheMappedMask() {
        QualityRule rule = rule(RuleType.MASK_COVERAGE, RuleSeverity.ERROR, Map.of("masking", "PARTIAL"));

        ValidationFailedException error = catchThrowableOfType(() -> evaluator.evaluate(entity(), List.of(rule),
                dictionaries(), Map.of("customer.mobile", Masking.NONE)), ValidationFailedException.class);

        assertThat(error).isNotNull();
        assertThat(((List<?>) error.details().get("violations")).get(0).toString()).contains("customer.mobile");
    }

    private static QualityRule rule(RuleType type, RuleSeverity severity, Map<String, Object> params) {
        return QualityRule.create(UUID.randomUUID(), RuleScope.FIELD, new Code("customer.mobile"), type,
                severity, params);
    }

    private static LogicalEntity entity() {
        References references = new References();
        LogicalField mobile = LogicalField.dictionary(new Code("customer.mobile"), "Mobile",
                new Code("phone.mobile"), false, 64, null, null, false, Sensitivity.CONFIDENTIAL, null, references);
        LogicalField id = LogicalField.dictionary(new Code("customer.id"), "Id", new Code("basic.uuid"), true,
                null, null, null, true, Sensitivity.INTERNAL, null, references);
        return LogicalEntity.create(UUID.randomUUID(), new Code("customer"), "Customer", new Code("customer"),
                null, SemVer.parse("1.0.0"), null, List.of(id, mobile), references);
    }

    private static Map<String, DictionaryItem> dictionaries() {
        DictionaryItem mobile = DictionaryItem.restore(UUID.randomUUID(), new Code("phone.mobile"), "Mobile",
                DataType.STRING, 64, null, null, false, null, null, Sensitivity.CONFIDENTIAL, LifecycleStatus.ACTIVE);
        DictionaryItem uuid = DictionaryItem.restore(UUID.randomUUID(), new Code("basic.uuid"), "Uuid",
                DataType.UUID, null, null, null, true, null, null, Sensitivity.INTERNAL, LifecycleStatus.ACTIVE);
        return Map.of("phone.mobile", mobile, "basic.uuid", uuid);
    }

    private static final class References implements ModelReferences {

        private final Map<String, LifecycleStatus> concepts = Map.of("customer", LifecycleStatus.ACTIVE);
        private final Map<String, DictionaryConstraint> dictionaries = new LinkedHashMap<>();

        private References() {
            dictionaries.put("phone.mobile", new DictionaryConstraint(new Code("phone.mobile"), DataType.STRING,
                    false, 64, null, null, Sensitivity.CONFIDENTIAL, LifecycleStatus.ACTIVE));
            dictionaries.put("basic.uuid", new DictionaryConstraint(new Code("basic.uuid"), DataType.UUID,
                    true, null, null, null, Sensitivity.INTERNAL, LifecycleStatus.ACTIVE));
        }

        @Override
        public Optional<LifecycleStatus> conceptStatus(Code code) {
            return Optional.ofNullable(concepts.get(code.value()));
        }

        @Override
        public Optional<DictionaryConstraint> dictionary(Code code) {
            return Optional.ofNullable(dictionaries.get(code.value()));
        }

        @Override
        public Optional<EntityView> entity(Code code) {
            return Optional.empty();
        }
    }
}
