package cn.org.openbanking.dcc.app;

import cn.org.openbanking.dcc.app.concept.ApplyUseCase;
import cn.org.openbanking.dcc.app.drift.DriftUseCase;
import cn.org.openbanking.dcc.app.drift.DriftUseCase.Finding;
import cn.org.openbanking.dcc.app.materialize.MapUseCase;
import cn.org.openbanking.dcc.app.support.AppFixture;
import cn.org.openbanking.dcc.domain.artifact.Artifact;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.shared.Code;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DriftUseCaseTest {

    private final AppFixture fixture = new AppFixture();

    @Test
    void noDriftReturnsEmptyFindings() {
        MapUseCase.Result mapped = map();

        DriftUseCase.Result result = drift().execute(new DriftUseCase.Command("crm"));

        assertThat(result.findings()).isEmpty();
        String storedHash = fixture.artifacts.findByApplication(new Code("crm")).get(0).contentHash();
        assertThat(storedHash).isEqualTo(mapped.artifacts().get(0).contentHash());
    }

    @Test
    void outdatedVersionWhenEntityHasNewerCurrentVersion() {
        map();
        extendEntity();

        List<Finding> findings = drift().execute(new DriftUseCase.Command("crm")).findings();

        assertThat(findings).extracting(Finding::kind).containsExactly("OUTDATED_VERSION");
        Finding finding = findings.get(0);
        assertThat(finding.ref()).isEqualTo("crm.customer");
        assertThat(finding.severity()).isEqualTo("ERROR");
        assertThat(finding.expected()).isEqualTo("1.2.0");
        assertThat(finding.actual()).isEqualTo("1.1.0");
    }

    @Test
    void missingArtifactWhenMaterializationHasNoCarrierRow() {
        MapUseCase.Result mapped = map();
        fixture.artifacts.deleteByMaterialization(UUID.fromString(mapped.materializationId()));

        List<Finding> findings = drift().execute(new DriftUseCase.Command("crm")).findings();

        assertThat(findings).extracting(Finding::kind).containsExactly("MISSING_ARTIFACT");
        Finding finding = findings.get(0);
        assertThat(finding.ref()).isEqualTo("crm.customer");
        assertThat(finding.severity()).isEqualTo("ERROR");
        assertThat(finding.expected()).isNotBlank();
        assertThat(finding.actual()).isNotBlank();
    }

    @Test
    void hashMismatchWhenArtifactWasTamperedWith() {
        MapUseCase.Result mapped = map();
        Artifact stored = fixture.artifacts.findByApplication(new Code("crm")).get(0);
        fixture.artifacts.save(new Artifact(stored.id(), stored.tenant(), stored.materializationId(),
                stored.kind(), stored.ref(), "sha256:tampered", stored.createdAt()));

        List<Finding> findings = drift().execute(new DriftUseCase.Command("crm")).findings();

        assertThat(findings).extracting(Finding::kind).containsExactly("HASH_MISMATCH");
        Finding finding = findings.get(0);
        assertThat(finding.ref()).isEqualTo("crm.customer");
        assertThat(finding.severity()).isEqualTo("ERROR");
        assertThat(finding.expected()).isEqualTo(mapped.artifacts().get(0).contentHash());
        assertThat(finding.actual()).isEqualTo("sha256:tampered");
    }

    @Test
    void applicationCodeIsRequired() {
        assertThatThrownBy(() -> drift().execute(new DriftUseCase.Command(" ")))
                .isInstanceOf(cn.org.openbanking.dcc.domain.shared.ValidationFailedException.class);
    }

    private DriftUseCase drift() {
        return new DriftUseCase(fixture.entities, fixture.materializations, fixture.artifacts);
    }

    private MapUseCase.Result map() {
        return new MapUseCase(fixture.entities, fixture.dictionaries, fixture.materializations,
                fixture.artifacts, fixture.tenants).execute(new MapUseCase.Command("customer", "1.1.0", "crm",
                        TargetKind.TABLE, "customer",
                        List.of(new MapUseCase.MappingCommand("customer.id", "id", null, null, null,
                                        Masking.NONE, false),
                                new MapUseCase.MappingCommand("customer.mobile", "mobile", 32, null, null,
                                        Masking.PARTIAL, false)),
                        List.of()));
    }

    private void extendEntity() {
        new ApplyUseCase(fixture.concepts, fixture.dictionaries, fixture.entities, fixture.changeRequests)
                .execute(new ApplyUseCase.Command(cn.org.openbanking.dcc.app.MetadataKind.ENTITY,
                        Map.of("code", "customer", "addFields", List.of(Map.of("code", "customer.nickname",
                                "name", "昵称", "dictionaryCode", "basic.text", "required", false,
                                "identity", false, "sensitivity", "PUBLIC"))),
                        cn.org.openbanking.dcc.app.ApplyMode.EXTEND,
                        "feat(customer): add optional nickname"));
    }
}
