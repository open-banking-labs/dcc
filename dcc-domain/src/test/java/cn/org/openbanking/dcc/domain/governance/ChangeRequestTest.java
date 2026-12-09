package cn.org.openbanking.dcc.domain.governance;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ConflictException;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChangeRequestTest {

    private static final Instant REQUESTED = Instant.parse("2026-12-08T10:00:00Z");
    private static final Instant DECIDED = Instant.parse("2026-12-08T11:00:00Z");

    @Test
    void approveMovesPendingToApprovedWithoutMutatingTheOriginal() {
        ChangeRequest request = request();

        ChangeRequest approved = request.approve(new DecisionPayload("bob", DECIDED, "looks good"));

        assertThat(request.status()).isEqualTo(ChangeRequestStatus.PENDING);
        assertThat(approved.status()).isEqualTo(ChangeRequestStatus.APPROVED);
        assertThat(approved.decidedBy()).isEqualTo("bob");
        assertThat(approved.decidedAt()).isEqualTo(DECIDED);
        assertThat(approved.diffSummary()).contains("REMOVE_FIELD").contains("customer.mobile");
    }

    @Test
    void rejectMovesPendingToRejected() {
        ChangeRequest rejected = request().reject("carol", DECIDED);

        assertThat(rejected.status()).isEqualTo(ChangeRequestStatus.REJECTED);
        assertThat(rejected.decidedBy()).isEqualTo("carol");
    }

    @Test
    void aDecidedRequestCannotBeDecidedAgain() {
        ChangeRequest approved = request().approve("bob", DECIDED);

        assertThatThrownBy(() -> approved.reject("carol", DECIDED))
                .isInstanceOf(ConflictException.class)
                .satisfies(error -> {
                    assertThat(((DomainException) error).errorCode()).isEqualTo(ErrorCode.CONFLICT);
                    assertThat(((DomainException) error).code()).isEqualTo("CONFLICT");
                });
    }

    private static ChangeRequest request() {
        return ChangeRequest.create(UUID.randomUUID(), new Code("customer"), "ENTITY", "BREAKING",
                Map.of("op", "REMOVE_FIELD", "fieldCode", "customer.mobile"), "alice", REQUESTED);
    }
}
