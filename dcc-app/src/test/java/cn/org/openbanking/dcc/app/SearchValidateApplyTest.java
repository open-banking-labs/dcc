package cn.org.openbanking.dcc.app;

import cn.org.openbanking.dcc.app.concept.ApplyUseCase;
import cn.org.openbanking.dcc.app.dictionary.DescribeUseCase;
import cn.org.openbanking.dcc.app.entity.ValidateUseCase;
import cn.org.openbanking.dcc.app.search.SearchUseCase;
import cn.org.openbanking.dcc.app.support.AppFixture;
import cn.org.openbanking.dcc.domain.model.ChangeKind;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import org.junit.jupiter.api.Test;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SearchValidateApplyTest {

    private final AppFixture fixture = new AppFixture();

    @Test
    void s01_searchFindsReusableDictionaryWithRealUsageCountAndSortedScores() {
        SearchUseCase useCase = new SearchUseCase(fixture.concepts, fixture.dictionaries, fixture.entities,
                fixture.counts);

        SearchUseCase.Result phone = useCase.execute(new SearchUseCase.Command("手机号", null, 10));
        assertThat(phone.results()).extracting(SearchUseCase.Hit::code).contains("phone.mobile");
        SearchUseCase.Hit hit = phone.results().stream()
                .filter(item -> item.code().equals("phone.mobile")).findFirst().orElseThrow();
        assertThat(hit.kind()).isEqualTo("DICTIONARY");
        assertThat(hit.usageCount()).isEqualTo(3);

        SearchUseCase.Result customer = useCase.execute(new SearchUseCase.Command("客户",
                List.of("CONCEPT", "ENTITY"), 10));
        assertThat(customer.results()).extracting(SearchUseCase.Hit::kind).containsExactly("CONCEPT", "ENTITY");
        assertThat(customer.results()).isSortedAccordingTo(
                Comparator.comparingDouble(SearchUseCase.Hit::score).reversed());
    }

    @Test
    void s02_validateReportsIdentityAmbiguousAndWritesNothing() {
        ValidateUseCase useCase = new ValidateUseCase(fixture.concepts, fixture.dictionaries, fixture.entities);
        String candidate = "customer.invalid";

        ValidateUseCase.Result result = useCase.execute(new ValidateUseCase.Command(MetadataKind.ENTITY,
                Map.of("code", candidate, "conceptCode", "customer",
                        "fields", List.of(identity("customer.id"), identity("customer.otherid"))), null));

        assertThat(result.valid()).isFalse();
        assertThat(result.violations()).extracting(ValidateUseCase.Violation::code)
                .contains("IDENTITY_AMBIGUOUS");
        assertThat(fixture.entities.findCurrent(new Code(candidate))).isEmpty();
        assertThat(fixture.entities.hasVersion(candidate, "1.1.0")).isFalse();
    }

    @Test
    void s03_applyCreatesConceptInDraftAndDescribeReadsIt() {
        ApplyUseCase apply = applyUseCase();
        String code = "customer.created";

        ApplyUseCase.Result result = apply.execute(new ApplyUseCase.Command(MetadataKind.CONCEPT,
                Map.of("code", code, "name", "客户创建", "definition", "新客户概念",
                        "aliases", List.of("client.created"), "owner", "owner"), ApplyMode.CREATE,
                "feat(customer): create concept"));

        assertThat(result.status()).isEqualTo("DRAFT");
        assertThat(result.code()).isEqualTo(code);
        DescribeUseCase.Result described = new DescribeUseCase(fixture.concepts, fixture.dictionaries,
                fixture.entities).execute(new DescribeUseCase.Command(MetadataKind.CONCEPT, code, null));
        assertThat(described.name()).isEqualTo("客户创建");
    }

    @Test
    void s04_compatibleExtensionSavesNewMinorVersion() {
        ApplyUseCase.Result result = applyUseCase().execute(new ApplyUseCase.Command(MetadataKind.ENTITY,
                Map.of("code", "customer", "addFields", List.of(nicknameField())), ApplyMode.EXTEND,
                "feat(customer): add optional nickname"));

        assertThat(result.changeKind()).isEqualTo(ChangeKind.COMPATIBLE);
        assertThat(result.version()).isEqualTo("1.2.0");
        assertThat(fixture.entities.hasVersion("customer", "1.2.0")).isTrue();
        assertThat(fixture.entities.findCurrent(fixture.customerCode).orElseThrow().fields()).hasSize(3);
    }

    @Test
    void s05_breakingChangeWritesOnlyChangeRequestAndKeepsPublishedVersion() {
        ApplyUseCase.Result result = applyUseCase().execute(new ApplyUseCase.Command(MetadataKind.ENTITY,
                Map.of("code", "customer", "removeFields", List.of("customer.mobile")), ApplyMode.EXTEND,
                "fix(customer): remove mobile"));

        assertThat(result.changeKind()).isEqualTo(ChangeKind.BREAKING);
        assertThat(result.changeRequestId()).isNotBlank();
        assertThat(result.status()).isEqualTo("PENDING_APPROVAL");
        assertThat(fixture.entities.findCurrent(fixture.customerCode).orElseThrow().version())
                .isEqualTo(SemVer.parse("1.1.0"));
        assertThat(fixture.entities.hasVersion("customer", "1.2.0")).isFalse();
        assertThat(fixture.entities.hasVersion("customer", "2.0.0")).isFalse();
        assertThat(fixture.changeRequests.proposals()).hasSize(1);
    }

    @Test
    void s06_mixedOptionalAndRequiredAdditionsRequireApproval() {
        ApplyUseCase.Result result = applyUseCase().execute(new ApplyUseCase.Command(MetadataKind.ENTITY,
                Map.of("code", "customer",
                        "addFields", List.of(nicknameField(), requiredEmailField())),
                ApplyMode.EXTEND, "feat(customer): add nickname and mandatory email"));

        assertThat(result.changeKind()).isEqualTo(ChangeKind.BREAKING);
        assertThat(result.status()).isEqualTo("PENDING_APPROVAL");
        assertThat(result.changeRequestId()).isNotBlank();
        assertThat(fixture.changeRequests.proposals()).hasSize(1);
        assertThat(fixture.entities.versions(fixture.customerCode)).hasSize(1);
        assertThat(fixture.entities.hasVersion("customer", "1.2.0")).isFalse();
        assertThat(fixture.entities.hasVersion("customer", "1.3.0")).isFalse();
        assertThat(fixture.entities.findCurrent(fixture.customerCode).orElseThrow().fields()).hasSize(2);
    }

    @Test
    void applyRequiresMessage() {
        assertThatThrownBy(() -> applyUseCase().execute(new ApplyUseCase.Command(MetadataKind.CONCEPT,
                Map.of("code", "customer.nomessage", "name", "No message"), ApplyMode.CREATE, " ")))
                .isInstanceOf(cn.org.openbanking.dcc.domain.shared.ValidationFailedException.class);
    }

    private ApplyUseCase applyUseCase() {
        return new ApplyUseCase(fixture.concepts, fixture.dictionaries, fixture.entities,
                fixture.changeRequests);
    }

    private static Map<String, Object> identity(String code) {
        return Map.of("code", code, "name", code, "dictionaryCode", "basic.uuid",
                "required", true, "identity", true, "sensitivity", "INTERNAL");
    }

    private static Map<String, Object> nicknameField() {
        return Map.of("code", "customer.nickname", "name", "昵称", "dictionaryCode", "basic.text",
                "required", false, "identity", false, "sensitivity", "PUBLIC");
    }

    private static Map<String, Object> requiredEmailField() {
        return Map.of("code", "customer.email", "name", "邮箱", "dictionaryCode", "basic.text",
                "required", true, "identity", false, "sensitivity", "PUBLIC");
    }
}
