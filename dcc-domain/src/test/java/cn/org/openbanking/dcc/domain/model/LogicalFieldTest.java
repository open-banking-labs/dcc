package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class LogicalFieldTest {

    private static final Code DICTIONARY = new Code("phone.mobile");
    private static final Code FIELD_CODE = new Code("customer.mobile");

    private final InMemoryModelReferences references = new InMemoryModelReferences();

    @BeforeEach
    void setUp() {
        references.dictionary(new DictionaryConstraint(DICTIONARY, DataType.STRING, true, 32, null, null,
                Sensitivity.CONFIDENTIAL, LifecycleStatus.ACTIVE));
    }

    @Test
    void s04_rejectsLooserLength() {
        DomainException error = catchThrowableOfType(
                () -> field(64, true, Sensitivity.CONFIDENTIAL), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.CONSTRAINT_LOOSER);
        assertThat(error.details().get("violation")).isEqualTo("length");
    }

    @Test
    void s04_rejectsLooserRequired() {
        DomainException error = catchThrowableOfType(
                () -> field(null, false, Sensitivity.CONFIDENTIAL), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.CONSTRAINT_LOOSER);
        assertThat(error.details().get("violation")).isEqualTo("required");
    }

    @Test
    void s04_acceptsTighterConstraints() {
        LogicalField field = field(16, true, Sensitivity.CONFIDENTIAL);

        assertThat(field.required()).isTrue();
        assertThat(field.length()).isEqualTo(16);
        assertThat(field.dictionaryCode()).isEqualTo(DICTIONARY);
    }

    @Test
    void s04_rejectsLoweredSensitivity() {
        DomainException error = catchThrowableOfType(
                () -> field(16, true, Sensitivity.INTERNAL), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.SENSITIVITY_LOWERED);
    }

    @Test
    void s04_rejectsScaleLoosening() {
        references.dictionary(new DictionaryConstraint(new Code("money.amount"), DataType.DECIMAL, true,
                null, 12, 2, Sensitivity.INTERNAL, LifecycleStatus.ACTIVE));

        DomainException error = catchThrowableOfType(() -> LogicalField.dictionary(
                new Code("order.amount"), "金额", new Code("money.amount"), true, null, 12, 1,
                false, Sensitivity.INTERNAL, null, references), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.CONSTRAINT_LOOSER);
        assertThat(error.details().get("violation")).isEqualTo("scale");
    }

    @Test
    void s04_rejectsFieldWithoutDictionaryOrInlineType() {
        DomainException error = catchThrowableOfType(
                () -> LogicalField.derived(FIELD_CODE, "Mobile", null, "1 + 1", false,
                        null, null, null, Sensitivity.INTERNAL, null),
                DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.FIELD_TYPE_AMBIGUOUS);
    }

    private LogicalField field(Integer length, boolean required, Sensitivity sensitivity) {
        return LogicalField.dictionary(FIELD_CODE, "Mobile", DICTIONARY, required, length, null, null,
                false, sensitivity, null, references);
    }
}
