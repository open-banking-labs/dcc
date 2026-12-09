package cn.org.openbanking.dcc.app;

import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EnumsTest {

    @Test
    void parsesCaseInsensitively() {
        assertThat(Enums.parse(TargetKind.class, "table", "targetKind")).isEqualTo(TargetKind.TABLE);
    }

    @Test
    void missingValueIsValidationFailure() {
        assertThatThrownBy(() -> Enums.parse(TargetKind.class, null, "targetKind"))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("targetKind is required");
        assertThatThrownBy(() -> Enums.parse(TargetKind.class, "  ", "targetKind"))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("targetKind is required");
    }

    @Test
    void unknownValueIsValidationFailure() {
        assertThatThrownBy(() -> Enums.parse(TargetKind.class, "VIEW", "targetKind"))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("targetKind is invalid");
    }
}
