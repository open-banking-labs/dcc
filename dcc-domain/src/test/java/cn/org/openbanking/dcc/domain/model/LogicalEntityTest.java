package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class LogicalEntityTest {

    private static final Code CONCEPT = new Code("customer");
    private static final Code UUID_DICT = new Code("basic.uuid");
    private static final Code TEXT_DICT = new Code("basic.text");
    private static final Code MOBILE_DICT = new Code("phone.mobile");

    private final InMemoryModelReferences references = new InMemoryModelReferences();

    @BeforeEach
    void setUp() {
        references.concept(CONCEPT, LifecycleStatus.ACTIVE);
        references.dictionary(new DictionaryConstraint(UUID_DICT, DataType.UUID, true, null, null, null,
                Sensitivity.INTERNAL, LifecycleStatus.ACTIVE));
        references.dictionary(new DictionaryConstraint(TEXT_DICT, DataType.STRING, false, 64, null, null,
                Sensitivity.PUBLIC, LifecycleStatus.ACTIVE));
        references.dictionary(new DictionaryConstraint(MOBILE_DICT, DataType.STRING, true, 32, null, null,
                Sensitivity.CONFIDENTIAL, LifecycleStatus.ACTIVE));
    }

    @Test
    void s05_rejectsTwoIdentityFields() {
        DomainException error = catchThrowableOfType(() -> entity(new Code("customer"), null,
                List.of(identity(new Code("customer.id")), identity(new Code("customer.otherid")))),
                DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.IDENTITY_AMBIGUOUS);
    }

    @Test
    void s05_rejectsEntityWithoutIdentityField() {
        DomainException error = catchThrowableOfType(
                () -> entity(new Code("customer"), null, List.of(mobile())), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.IDENTITY_AMBIGUOUS);
    }

    @Test
    void s05_addFieldRejectsSecondIdentityField() {
        LogicalEntity draft = entity(new Code("customer"), null, List.of(identity(new Code("customer.id"))));

        DomainException error = catchThrowableOfType(
                () -> draft.addField(identity(new Code("customer.otherid"))), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.IDENTITY_AMBIGUOUS);
    }

    @Test
    void s06_rejectsExtendsCycle() {
        LogicalEntity base = entity(new Code("base"), null, List.of(identity(new Code("base.id")))).publish();
        references.entity(base);
        LogicalEntity derived = entity(new Code("derived"), base.code(),
                List.of(identity(new Code("derived.id")))).publish();
        references.entity(derived);

        assertThatThrownBy(() -> base.withExtends(derived.code(), references))
                .isInstanceOf(ExtendsCycleException.class)
                .hasMessageContaining("cycle");
    }

    @Test
    void s07_compatibleExtensionBumpsMinor() {
        LogicalEntity published = entity(new Code("customer"), null,
                List.of(identity(new Code("customer.id")), mobile())).publish();
        LogicalField nickname = LogicalField.dictionary(new Code("customer.nickname"), "昵称", TEXT_DICT,
                false, 16, null, null, false, Sensitivity.PUBLIC, null, references);

        VersionDecision decision = published.addField(nickname);

        assertThat(decision.kind()).isEqualTo(ChangeKind.COMPATIBLE);
        assertThat(decision.version()).isEqualTo(SemVer.parse("1.2.0"));
        assertThat(decision.entity().version()).isEqualTo(SemVer.parse("1.2.0"));
        assertThat(decision.approvalRequired()).isFalse();
        assertThat(published.version()).isEqualTo(SemVer.parse("1.1.0"));
        assertThat(published.fields()).hasSize(2);
    }

    @Test
    void s08_breakingChangeRequiresApprovalAndWritesNoVersion() {
        LogicalEntity published = entity(new Code("customer"), null,
                List.of(identity(new Code("customer.id")), mobile())).publish();

        DomainException error = catchThrowableOfType(
                () -> published.removeField(new Code("customer.mobile"), proposal -> false), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.BREAKING_REQUIRES_APPROVAL);
        ChangeRequestProposal proposal = (ChangeRequestProposal) error.details().get("proposal");
        assertThat(proposal.status()).isEqualTo("PENDING");
        assertThat(proposal.changeKind()).isEqualTo(ChangeKind.BREAKING);
        assertThat(proposal.diff()).containsEntry("op", "REMOVE_FIELD").containsEntry("fieldCode", "customer.mobile");
        assertThat(published.version()).isEqualTo(SemVer.parse("1.1.0"));
        assertThat(published.fields()).extracting(LogicalField::code).contains(new Code("customer.mobile"));
    }

    @Test
    void s08_approvedBreakingChangeBumpsMajor() {
        LogicalEntity published = entity(new Code("customer"), null,
                List.of(identity(new Code("customer.id")), mobile())).publish();

        VersionDecision decision = published.removeField(new Code("customer.mobile"), proposal -> true);

        assertThat(decision.kind()).isEqualTo(ChangeKind.BREAKING);
        assertThat(decision.version()).isEqualTo(SemVer.parse("2.0.0"));
        assertThat(decision.approvalRequired()).isTrue();
        assertThat(decision.entity().fields()).hasSize(1);
    }

    @Test
    void s08_rejectsRenamingPublishedFieldCode() {
        LogicalEntity published = entity(new Code("customer"), null,
                List.of(identity(new Code("customer.id")))).publish();

        DomainException error = catchThrowableOfType(
                () -> published.renameField(new Code("customer.id"), new Code("customer.identifier")),
                DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.FIELD_CODE_IMMUTABLE);
    }

    private LogicalEntity entity(Code code, Code extendsCode, List<LogicalField> fields) {
        return LogicalEntity.create(UUID.randomUUID(), code, "客户实体", CONCEPT, null,
                SemVer.parse("1.1.0"), extendsCode, fields, references);
    }

    private LogicalField identity(Code code) {
        return LogicalField.dictionary(code, "标识", UUID_DICT, true, null, null, null,
                true, Sensitivity.INTERNAL, null, references);
    }

    private LogicalField mobile() {
        return LogicalField.dictionary(new Code("customer.mobile"), "手机号", MOBILE_DICT, true, 32, null, null,
                false, Sensitivity.CONFIDENTIAL, null, references);
    }
}
