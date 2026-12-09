package cn.org.openbanking.dcc.app.governance;

import cn.org.openbanking.dcc.app.ApplyMode;
import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.concept.ApplyUseCase;
import cn.org.openbanking.dcc.app.support.AppFixture;
import cn.org.openbanking.dcc.domain.governance.ChangeRequest;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestRepository;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestStatus;
import cn.org.openbanking.dcc.domain.model.BreakingRequiresApprovalException;
import cn.org.openbanking.dcc.domain.model.ChangeKind;
import cn.org.openbanking.dcc.domain.model.ChangeRequestProposal;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Approval must actually apply the generated diff; a green APPROVE audit may never hide a no-op. */
class ChangeRequestApplyDiffTest {

    private final AppFixture fixture = new AppFixture();
    private final InMemoryChangeRequests requests = new InMemoryChangeRequests();
    private final List<String> audits = new ArrayList<>();

    @Test
    void approvedAddRequiredFieldAddsFieldBumpsVersionAndAuditsApprove() {
        ApplyUseCase.Result result = applyUseCase().execute(new ApplyUseCase.Command(MetadataKind.ENTITY,
                Map.of("code", "customer", "addFields", List.of(requiredEmail())), ApplyMode.EXTEND,
                "feat(customer): add required email"));

        assertThat(result.changeKind()).isEqualTo(ChangeKind.BREAKING);
        assertThat(result.status()).isEqualTo("PENDING_APPROVAL");
        ChangeRequestProposal proposal = fixture.changeRequests.proposals().get(0);
        assertThat(proposal.diff()).containsEntry("op", "ADD_REQUIRED_FIELD")
                .containsEntry("fieldCode", "customer.email");
        @SuppressWarnings("unchecked")
        Map<String, Object> definition = (Map<String, Object>) proposal.diff().get("field");
        assertThat(definition)
                .containsEntry("code", "customer.email")
                .containsEntry("name", "邮箱")
                .containsEntry("dictionaryCode", "basic.text")
                .containsEntry("required", true)
                .containsEntry("identity", false)
                .containsEntry("sensitivity", "PUBLIC");

        ChangeRequest pending = pending(proposal);
        requests.save(pending);
        ChangeRequest approved = useCase().approve(pending.id(), "bob", "ok");

        assertThat(approved.status()).isEqualTo(ChangeRequestStatus.APPROVED);
        LogicalEntity current = fixture.entities.findCurrent(fixture.customerCode).orElseThrow();
        assertThat(current.fields()).extracting(LogicalField::code).contains(new Code("customer.email"));
        assertThat(current.fields()).hasSize(3);
        assertThat(current.version()).isEqualTo(SemVer.parse("1.2.0"));
        assertThat(fixture.entities.versions(fixture.customerCode)).hasSize(2);
        assertThat(audits).containsExactly("APPROVE");
    }

    @Test
    void approvedChangeExtendsAppliesInheritance() {
        LogicalEntity parent = publishedParent();
        ChangeRequestProposal proposal = extendsProposal(parent.code());
        assertThat(proposal.diff()).containsEntry("op", "CHANGE_EXTENDS")
                .containsEntry("parentCode", "base.customer");

        ChangeRequest pending = pending(proposal);
        requests.save(pending);
        useCase().approve(pending.id(), "bob", "ok");

        LogicalEntity current = fixture.entities.findCurrent(fixture.customerCode).orElseThrow();
        assertThat(current.extendsCode()).contains(parent.code());
        assertThat(current.version()).isEqualTo(SemVer.parse("2.0.0"));
        assertThat(fixture.entities.versions(fixture.customerCode)).hasSize(2);
        assertThat(audits).containsExactly("APPROVE");
    }

    @Test
    void unknownOpFailsApprovalWithoutApplyingOrAuditing() {
        ChangeRequest pending = ChangeRequest.restore(UUID.randomUUID(), fixture.customerCode, "ENTITY",
                "BREAKING", Map.of("op", "TELEPORT_FIELD", "fieldCode", "customer.mobile"),
                ChangeRequestStatus.PENDING, "agent", Instant.now(), null, null, null);
        requests.save(pending);

        assertThatThrownBy(() -> useCase().approve(pending.id(), "bob", "ok"))
                .isInstanceOf(ValidationFailedException.class)
                .satisfies(error -> assertThat(((DomainException) error).errorCode())
                        .isEqualTo(ErrorCode.VALIDATION_FAILED));
        assertThat(requests.findById(pending.id()).orElseThrow().status())
                .isEqualTo(ChangeRequestStatus.PENDING);
        assertThat(fixture.entities.findCurrent(fixture.customerCode).orElseThrow().version())
                .isEqualTo(SemVer.parse("1.1.0"));
        assertThat(fixture.entities.versions(fixture.customerCode)).hasSize(1);
        assertThat(audits).isEmpty();
    }

    private ChangeRequestUseCase useCase() {
        return new ChangeRequestUseCase(requests, fixture.entities,
                (actor, action, targetType, targetCode, detail) -> audits.add(action));
    }

    private ApplyUseCase applyUseCase() {
        return new ApplyUseCase(fixture.concepts, fixture.dictionaries, fixture.entities,
                fixture.changeRequests);
    }

    private LogicalEntity publishedParent() {
        LogicalField id = LogicalField.dictionary(new Code("base.customer.id"), "标识", fixture.idDictionary,
                true, null, null, null, true, Sensitivity.INTERNAL, null, fixture.entities);
        LogicalEntity parent = LogicalEntity.create(UUID.randomUUID(), new Code("base.customer"), "基础客户",
                fixture.conceptCode, null, SemVer.parse("1.0.0"), null, List.of(id), fixture.entities).publish();
        return fixture.entities.save(parent);
    }

    private ChangeRequestProposal extendsProposal(Code parent) {
        try {
            fixture.published.withExtends(parent, fixture.entities);
            throw new AssertionError("Expected a breaking CHANGE_EXTENDS proposal");
        } catch (BreakingRequiresApprovalException error) {
            return (ChangeRequestProposal) error.details().get("proposal");
        }
    }

    private static ChangeRequest pending(ChangeRequestProposal proposal) {
        return ChangeRequest.restore(UUID.randomUUID(), proposal.targetCode(), "ENTITY",
                proposal.changeKind().name(), new LinkedHashMap<>(proposal.diff()),
                ChangeRequestStatus.PENDING, "agent", Instant.now(), null, null, null);
    }

    private static Map<String, Object> requiredEmail() {
        return Map.of("code", "customer.email", "name", "邮箱", "dictionaryCode", "basic.text",
                "required", true, "identity", false, "sensitivity", "PUBLIC");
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
