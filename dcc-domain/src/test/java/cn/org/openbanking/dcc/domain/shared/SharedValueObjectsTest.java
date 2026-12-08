package cn.org.openbanking.dcc.domain.shared;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class SharedValueObjectsTest {

    @Test
    void s01_acceptsValidCodeAndRejectsInvalidCode() {
        assertThat(new Code("customer.mobile").value()).isEqualTo("customer.mobile");

        DomainException error = catchThrowableOfType(() -> new Code("Customer"), DomainException.class);
        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
        assertThat(error.details().get("violations")).isEqualTo(java.util.List.of("code must match [a-z][a-z0-9_.]{1,63}"));
    }

    @Test
    void s01_validationExceptionCarriesContractErrorCode() {
        ValidationFailedException error = catchThrowableOfType(
                () -> new Code("x"), ValidationFailedException.class);

        assertThat(error).isNotNull();
        assertThat(error.code()).isEqualTo("VALIDATION_FAILED");
        assertThatThrownBy(() -> new Code("x"))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Invalid code");
    }

    @Test
    void s03_exposesDataTypesAndOrderedSensitivity() {
        assertThat(DataType.values()).contains(DataType.STRING, DataType.DECIMAL, DataType.ENUM, DataType.JSON);
        assertThat(Sensitivity.CONFIDENTIAL.atLeast(Sensitivity.INTERNAL)).isTrue();
        assertThat(Sensitivity.INTERNAL.atLeast(Sensitivity.CONFIDENTIAL)).isFalse();
        assertThat(LifecycleStatus.DRAFT.canTransitionTo(LifecycleStatus.ACTIVE)).isTrue();
        assertThat(LifecycleStatus.ACTIVE.canTransitionTo(LifecycleStatus.DRAFT)).isFalse();
        assertThat(LifecycleStatus.DEPRECATED.canBeNewlyReferenced()).isFalse();
    }

    @Test
    void s07_semVerBumpsMinorAndMajor() {
        assertThat(SemVer.parse("1.1.0").nextMinor()).isEqualTo(new SemVer(1, 2, 0));
        assertThat(SemVer.parse("1.1.0").nextMajor()).isEqualTo(new SemVer(2, 0, 0));
        assertThat(SemVer.parse("1.1.2").nextPatch()).hasToString("1.1.3");
        assertThat(SemVer.parse("1.2.0")).isGreaterThan(SemVer.parse("1.1.9"));
    }
}
