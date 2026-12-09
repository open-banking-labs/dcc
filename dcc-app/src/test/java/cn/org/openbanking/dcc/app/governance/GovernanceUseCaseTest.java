package cn.org.openbanking.dcc.app.governance;

import cn.org.openbanking.dcc.app.GeneratedArtifact;
import cn.org.openbanking.dcc.app.GeneratorPort;
import cn.org.openbanking.dcc.app.MetadataKind;
import cn.org.openbanking.dcc.app.TargetFormat;
import cn.org.openbanking.dcc.app.entity.ValidateUseCase;
import cn.org.openbanking.dcc.app.generate.GenerateUseCase;
import cn.org.openbanking.dcc.app.support.AppFixture;
import cn.org.openbanking.dcc.domain.governance.AuditEntry;
import cn.org.openbanking.dcc.domain.governance.ChangeRequest;
import cn.org.openbanking.dcc.domain.governance.ChangeRequestStatus;
import cn.org.openbanking.dcc.domain.governance.QualityRule;
import cn.org.openbanking.dcc.domain.governance.RuleScope;
import cn.org.openbanking.dcc.domain.governance.RuleSeverity;
import cn.org.openbanking.dcc.domain.governance.RuleType;
import cn.org.openbanking.dcc.domain.materialize.FieldMapping;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** S-01..S-05 at the use-case boundary, with the same in-memory ports the other cases use. */
class GovernanceUseCaseTest {

    private final AppFixture fixture = new AppFixture();
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), ZoneOffset.UTC);

    @Test
    void s01_pendingListReturnsTargetAndDiffSummary() {
        pendingRemoval();

        List<ChangeRequestUseCase.View> pending = approvals().list(ChangeRequestStatus.PENDING);

        assertThat(pending).hasSize(1);
        assertThat(pending.get(0).targetCode()).isEqualTo("customer");
        assertThat(pending.get(0).diffSummary()).isEqualTo("REMOVE_FIELD customer.mobile");
        assertThat(pending.get(0).status()).isEqualTo("PENDING");
        assertThat(approvals().list(ChangeRequestStatus.REJECTED)).isEmpty();
    }

    @Test
    void s02_approvalAppliesRemovalAndCreatesMajorVersion() {
        UUID id = pendingRemoval();

        ChangeRequestUseCase.View decided = approvals().approve(id,
                new ChangeRequestUseCase.Decision("alice", "approved after review"));

        assertThat(decided.status()).isEqualTo("APPROVED");
        assertThat(fixture.reviews.find(id).orElseThrow().status()).isEqualTo(ChangeRequestStatus.APPROVED);
        assertThat(fixture.entities.findCurrent(fixture.customerCode).orElseThrow().version())
                .isEqualTo(SemVer.parse("2.0.0"));
        assertThat(fixture.entities.findCurrent(fixture.customerCode).orElseThrow().field(fixture.mobileField))
                .isEmpty();
        assertThat(fixture.audits.entries()).singleElement().satisfies(this::assertApprovalAudit);
    }

    @Test
    void s03_rejectionKeepsVersionAndStillWritesAudit() {
        UUID id = pendingRemoval();

        ChangeRequestUseCase.View decided = approvals().reject(id,
                new ChangeRequestUseCase.Decision("bob", "not now"));

        assertThat(decided.status()).isEqualTo("REJECTED");
        assertThat(fixture.reviews.find(id).orElseThrow().status()).isEqualTo(ChangeRequestStatus.REJECTED);
        assertThat(fixture.entities.findCurrent(fixture.customerCode).orElseThrow().version())
                .isEqualTo(SemVer.parse("1.1.0"));
        assertThat(fixture.audits.entries()).singleElement().satisfies(entry -> {
            assertThat(entry.actor()).isEqualTo("bob");
            assertThat(entry.action()).isEqualTo("CHANGE_REQUEST_REJECTED");
            assertThat(entry.detail()).containsEntry("status", "REJECTED").containsEntry("note", "not now");
        });
    }

    @Test
    void s04_errorRuleBlocksValidationAndGeneration() {
        QualityRule rule = lengthRule(16);
        ValidateUseCase validate = new ValidateUseCase(fixture.concepts, fixture.dictionaries, fixture.entities,
                new RuleEvaluations(() -> List.of(rule)));

        ValidateUseCase.Result result = validate.execute(new ValidateUseCase.Command(MetadataKind.ENTITY,
                Map.of("code", "customer", "conceptCode", "customer", "fields", List.of(
                        Map.of("code", "customer.id", "dictionaryCode", "basic.uuid", "required", true,
                                "identity", true, "sensitivity", "INTERNAL"),
                        Map.of("code", "customer.mobile", "dictionaryCode", "phone.mobile", "required", true,
                                "length", 32, "sensitivity", "CONFIDENTIAL"))), null));

        assertThat(result.valid()).isFalse();
        assertThat(result.violations()).singleElement().satisfies(violation -> {
            assertThat(violation.code()).isEqualTo(rule.code().value());
            assertThat(violation.path()).isEqualTo("fields.customer.mobile");
        });

        GenerateUseCase generate = generating(new RuleEvaluations(() -> List.of(rule)));
        assertThatThrownBy(() -> generate.execute(new GenerateUseCase.Command("customer", "1.1.0", "app.gov",
                "TABLE", "t_gov", "DDL")))
                .isInstanceOf(ValidationFailedException.class)
                .satisfies(error -> assertThat(((ValidationFailedException) error).details()
                        .get("violations").toString()).contains(rule.code().value()));
    }

    @Test
    void s05_qualityRuleCrudUsesStoreAndDerivedCode() {
        QualityRuleUseCase rules = rules();

        QualityRuleUseCase.View created = rules.create(new QualityRuleUseCase.CreateCommand(null, RuleScope.FIELD,
                fixture.mobileField, RuleType.LENGTH, RuleSeverity.ERROR, Map.of("max", 32)));

        assertThat(created.code()).isEqualTo("field.customer.mobile.length");
        assertThat(created.expression()).isEqualTo("max=32");
        assertThat(rules.list()).extracting(QualityRuleUseCase.View::code).containsExactly(created.code());

        rules.delete(created.code());
        assertThat(rules.list()).isEmpty();
    }

    @Test
    void warningRulesAreReportedWithoutBlockingGeneration() {
        QualityRule warning = QualityRule.create(UUID.randomUUID(), RuleScope.FIELD, fixture.mobileField,
                RuleType.LENGTH, RuleSeverity.WARN, Map.of("max", 16));
        ValidateUseCase validate = new ValidateUseCase(fixture.concepts, fixture.dictionaries, fixture.entities,
                new RuleEvaluations(() -> List.of(warning));

        ValidateUseCase.Result result = validate.execute(new ValidateUseCase.Command(MetadataKind.ENTITY,
                Map.of("code", "customer", "conceptCode", "customer", "fields", List.of(
                        Map.of("code", "customer.id", "dictionaryCode", "basic.uuid", "required", true,
                                "identity", true, "sensitivity", "INTERNAL"),
                        Map.of("code", "customer.mobile", "dictionaryCode", "phone.mobile", "required", true,
                                "length", 32, "sensitivity", "CONFIDENTIAL"))), null));

        assertThat(result.valid()).isTrue();
        assertThat(result.warnings()).singleElement().asString().contains(warning.code().value());
    }

    private void assertApprovalAudit(AuditEntry entry) {
        assertThat(entry.actor()).isEqualTo("alice");
        assertThat(entry.action()).isEqualTo("CHANGE_REQUEST_APPROVED");
        assertThat(entry.targetCode()).isEqualTo("customer");
        assertThat(entry.detail()).containsEntry("status", "APPROVED")
                .containsEntry("toVersion", "2.0.0");
        assertThat(entry.at()).isEqualTo(clock.instant());
    }

    private UUID pendingRemoval() {
        UUID id = UUID.randomUUID();
        fixture.reviews.put(ChangeRequest.create(id, fixture.customerCode, "ENTITY", "BREAKING",
                Map.of("op", "REMOVE_FIELD", "fieldCode", fixture.mobileField.value()), "agent", clock.instant()));
        return id;
    }

    private QualityRule lengthRule(int max) {
        return QualityRule.create(UUID.randomUUID(), RuleScope.FIELD, fixture.mobileField, RuleType.LENGTH,
                RuleSeverity.ERROR, Map.of("max", max));
    }

    private ChangeRequestUseCase approvals() {
        return new ChangeRequestUseCase(fixture.entities, fixture.reviews, fixture.audits, clock);
    }

    private QualityRuleUseCase rules() {
        return new QualityRuleUseCase(fixture.qualityRules, UUID::randomUUID);
    }

    private GenerateUseCase generating(RuleEvaluations rules) {
        Materialization materialization = Materialization.create(UUID.randomUUID(), fixture.published.code(),
                fixture.published.version(), new Code("app.gov"), TargetKind.TABLE, "t_gov", List.of(
                        FieldMapping.of(fixture.idField, "id", null, null, null, Masking.NONE, false),
                        FieldMapping.of(fixture.mobileField, "mobile", null, null, null, Masking.HASH, false)),
                List.of(), fixture.entities, fixture.materializations);
        fixture.materializations.save(materialization);
        GeneratorPort generator = (entity, mapping, dictionaries, format) ->
                List.of(new GeneratedArtifact("ddl.sql", "text/plain", "create table t_gov", "hash"));
        return new GenerateUseCase(fixture.entities, fixture.dictionaries, fixture.materializations, generator, rules);
    }
}
