package cn.org.openbanking.dcc.app;

import cn.org.openbanking.dcc.app.concept.ApplyUseCase;
import cn.org.openbanking.dcc.app.governance.ChangeRequestUseCase;
import cn.org.openbanking.dcc.app.support.AppFixture;
import cn.org.openbanking.dcc.domain.governance.ChangeRequest;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestRepository;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestStatus;
import cn.org.openbanking.dcc.domain.platform.QuotaExceededException;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.ConflictException;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.NotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Use-case coverage for platform quota blocking and governance list semantics. */
class QuotaAndChangeRequestListTest {

    private final AppFixture fixture = new AppFixture();

    @Test
    void s02_applyEntityChecksQuotaBeforeSaving() {
        AtomicInteger checks = new AtomicInteger();
        ApplyUseCase apply = new ApplyUseCase(fixture.concepts, fixture.dictionaries, fixture.entities,
                fixture.changeRequests, () -> {
                    checks.incrementAndGet();
                    throw new QuotaExceededException("Entity quota exceeded");
                });
        String code = "customer.quota";

        assertThatThrownBy(() -> apply.execute(new ApplyUseCase.Command(MetadataKind.ENTITY,
                entityPayload(code), ApplyMode.CREATE, "feat(customer): create over quota")))
                .isInstanceOf(DomainException.class)
                .extracting(error -> ((DomainException) error).errorCode())
                .isEqualTo(ErrorCode.QUOTA_EXCEEDED);

        assertThat(checks.get()).isEqualTo(1);
        assertThat(fixture.entities.findCurrent(new Code(code))).isEmpty();
    }

    @Test
    void listWithoutStatusReturnsAllStatuses() {
        ChangeRequestRepository repository = new InMemoryChangeRequests();
        ChangeRequest pending = request("pending", ChangeRequestStatus.PENDING);
        ChangeRequest approved = request("approved", ChangeRequestStatus.APPROVED);
        ChangeRequest rejected = request("rejected", ChangeRequestStatus.REJECTED);
        repository.save(pending);
        repository.save(approved);
        repository.save(rejected);
        ChangeRequestUseCase useCase = new ChangeRequestUseCase(repository, fixture.entities,
                (actor, action, targetType, targetCode, detail) -> {
                });

        assertThat(useCase.list(null)).extracting(ChangeRequest::id)
                .containsExactlyInAnyOrder(pending.id(), approved.id(), rejected.id());
        assertThat(useCase.list(ChangeRequestStatus.PENDING)).extracting(ChangeRequest::id)
                .containsExactly(pending.id());
    }

    @Test
    void approveChecksPendingBeforeApplyingDiffAndSecondApprovalIsRejected() {
        ChangeRequestRepository repository = new InMemoryChangeRequests();
        ChangeRequest pending = removalRequest(UUID.randomUUID(), ChangeRequestStatus.PENDING);
        repository.save(pending);
        AtomicInteger audits = new AtomicInteger();
        ChangeRequestUseCase useCase = new ChangeRequestUseCase(repository, fixture.entities,
                (actor, action, targetType, targetCode, detail) -> audits.incrementAndGet());

        assertThat(useCase.approve(pending.id(), "bob", "ok").status())
                .isEqualTo(ChangeRequestStatus.APPROVED);
        assertThat(fixture.entities.hasVersion("customer", "2.0.0")).isTrue();

        assertThatThrownBy(() -> useCase.approve(pending.id(), "bob", "again"))
                .isInstanceOf(ConflictException.class)
                .satisfies(error -> assertThat(((DomainException) error).errorCode())
                        .isEqualTo(ErrorCode.CONFLICT));
        assertThat(fixture.entities.versions(fixture.customerCode)).hasSize(2);
        assertThat(audits.get()).isEqualTo(1);
    }

    @Test
    void decidedRequestIsRejectedBeforeDiffIsApplied() {
        ChangeRequestRepository repository = new InMemoryChangeRequests();
        ChangeRequest approved = request("missing", ChangeRequestStatus.APPROVED);
        repository.save(approved);
        ChangeRequestUseCase useCase = new ChangeRequestUseCase(repository, fixture.entities,
                (actor, action, targetType, targetCode, detail) -> { });

        assertThatThrownBy(() -> useCase.approve(approved.id(), "bob", "again"))
                .isInstanceOf(ConflictException.class)
                .satisfies(error -> assertThat(((DomainException) error).code()).isEqualTo("CONFLICT"));
    }

    @Test
    void failedApplyDiffLeavesRequestPendingAndWritesNoAudit() {
        ChangeRequestRepository repository = new InMemoryChangeRequests();
        ChangeRequest pending = request("missing", ChangeRequestStatus.PENDING);
        repository.save(pending);
        AtomicInteger audits = new AtomicInteger();
        ChangeRequestUseCase useCase = new ChangeRequestUseCase(repository, fixture.entities,
                (actor, action, targetType, targetCode, detail) -> audits.incrementAndGet());

        assertThatThrownBy(() -> useCase.approve(pending.id(), "bob", "ok"))
                .isInstanceOf(NotFoundException.class);
        assertThat(repository.findById(pending.id()).orElseThrow().status())
                .isEqualTo(ChangeRequestStatus.PENDING);
        assertThat(audits.get()).isZero();
    }

    @Test
    void approvalMethodsAreTransactional() throws Exception {
        assertThat(ChangeRequestUseCase.class.getMethod("approve", UUID.class, String.class, String.class)
                .isAnnotationPresent(Transactional.class)).isTrue();
        assertThat(ChangeRequestUseCase.class.getMethod("reject", UUID.class, String.class, String.class)
                .isAnnotationPresent(Transactional.class)).isTrue();
    }

    private static ChangeRequest request(String suffix, ChangeRequestStatus status) {
        return ChangeRequest.restore(UUID.randomUUID(), new Code("customer." + suffix), "ENTITY", "BREAKING",
                Map.of("op", "REMOVE_FIELD", "fieldCode", "customer." + suffix + ".mobile"), status,
                "agent", Instant.now(), null, null, null);
    }

    private static ChangeRequest removalRequest(UUID id, ChangeRequestStatus status) {
        return ChangeRequest.restore(id, new Code("customer"), "ENTITY", "BREAKING",
                Map.of("op", "REMOVE_FIELD", "fieldCode", "customer.mobile"), status,
                "alice", Instant.now(), null, null, null);
    }

    private static Map<String, Object> entityPayload(String code) {
        return Map.of("code", code, "conceptCode", "customer", "name", "客户实体",
                "fields", List.of(Map.of("code", code + ".id", "name", "标识",
                        "dictionaryCode", "basic.uuid", "required", true, "identity", true,
                        "sensitivity", "INTERNAL")));
    }

    private static final class InMemoryChangeRequests implements ChangeRequestRepository {

        private final Map<UUID, ChangeRequest> rows = new LinkedHashMap<>();

        @Override
        public ChangeRequest save(ChangeRequest request) {
            rows.put(request.id(), request);
            return request;
        }

        @Override
        public Optional<ChangeRequest> findById(UUID id) {
            return Optional.ofNullable(rows.get(id));
        }

        @Override
        public List<ChangeRequest> findByStatus(ChangeRequestStatus status) {
            return rows.values().stream().filter(request -> request.status() == status).toList();
        }

        @Override
        public List<ChangeRequest> findAll() {
            return List.copyOf(rows.values());
        }
    }
}
