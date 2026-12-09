package cn.org.openbanking.dcc.app;

import cn.org.openbanking.dcc.app.concept.ApplyUseCase;
import cn.org.openbanking.dcc.app.dictionary.DescribeUseCase;
import cn.org.openbanking.dcc.app.materialize.MapUseCase;
import cn.org.openbanking.dcc.app.support.AppFixture;
import cn.org.openbanking.dcc.domain.artifact.Artifact;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.materialize.MaterializationDigest;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class MapDescribeTest {

    private final AppFixture fixture = new AppFixture();

    @Test
    void s06_mapSavesProjectionAndRejectsDuplicateTarget() {
        MapUseCase useCase = new MapUseCase(fixture.entities, fixture.dictionaries, fixture.materializations,
                fixture.artifacts, fixture.tenants);
        MapUseCase.Command command = mapCommand();

        MapUseCase.Result result = useCase.execute(command);

        assertThat(result.materializationId()).isNotBlank();
        assertThat(result.artifacts()).hasSize(1);
        assertThat(result.artifacts().get(0).kind()).isEqualTo("TABLE");
        assertThat(fixture.materializations.size()).isEqualTo(1);

        DomainException error = catchThrowableOfType(() -> useCase.execute(command), DomainException.class);
        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.TARGET_DUPLICATE);
        assertThat(fixture.materializations.size()).isEqualTo(1);
    }

    @Test
    void mapPersistsArtifactWithResultHashAndMaterializationLink() {
        MapUseCase useCase = new MapUseCase(fixture.entities, fixture.dictionaries, fixture.materializations,
                fixture.artifacts, fixture.tenants);

        MapUseCase.Result result = useCase.execute(mapCommand());

        List<Artifact> rows = fixture.artifacts.findByApplication(new Code("crm"));
        assertThat(rows).hasSize(1);
        Artifact row = rows.get(0);
        assertThat(row.materializationId().toString()).isEqualTo(result.materializationId());
        assertThat(row.contentHash()).isEqualTo(result.artifacts().get(0).contentHash());
        assertThat(row.contentHash()).isEqualTo(MaterializationDigest.of(
                fixture.materializations.findById(UUID.fromString(result.materializationId())).orElseThrow()));
        assertThat(row.kind()).isEqualTo(TargetKind.TABLE);
        assertThat(row.ref()).isEqualTo("crm.customer");
        assertThat(row.tenant()).isEqualTo(fixture.tenants.current());
        assertThat(row.createdAt()).isNotNull();
    }

    @Test
    void repeatedMapOfSameTargetReplacesArtifactInsteadOfAddingRow() {
        UUID materializationId = UUID.randomUUID();
        MapUseCase useCase = new MapUseCase(fixture.entities, fixture.dictionaries, fixture.materializations,
                fixture.artifacts, fixture.tenants, () -> materializationId);

        MapUseCase.Result first = useCase.execute(mapCommand());
        fixture.materializations.remove(UUID.fromString(first.materializationId()));
        MapUseCase.Result second = useCase.execute(mapCommand());

        assertThat(second.materializationId()).isEqualTo(first.materializationId());
        assertThat(fixture.artifacts.size()).isEqualTo(1);
        assertThat(fixture.artifacts.findByApplication(new Code("crm")))
                .extracting(Artifact::contentHash)
                .containsExactly(second.artifacts().get(0).contentHash());
    }

    @Test
    void s07_describeEntityInlinesReferencedDictionaryTypeAndConstraints() {
        applyUseCase().execute(new ApplyUseCase.Command(MetadataKind.ENTITY,
                Map.of("code", "customer", "addFields", List.of(nicknameField())), ApplyMode.EXTEND,
                "feat(customer): add optional nickname"));

        DescribeUseCase.Result result = new DescribeUseCase(fixture.concepts, fixture.dictionaries,
                fixture.entities).execute(new DescribeUseCase.Command(MetadataKind.ENTITY, "customer", "1.2.0"));

        assertThat(result.version()).isEqualTo("1.2.0");
        assertThat(result.fields()).hasSize(3);
        DescribeUseCase.FieldView mobile = result.fields().stream()
                .filter(field -> field.code().equals("customer.mobile")).findFirst().orElseThrow();
        assertThat(mobile.dictionaryCode()).isEqualTo("phone.mobile");
        assertThat(mobile.dataType()).isEqualTo("STRING");
        assertThat(mobile.dictionary()).isNotNull();
        assertThat(mobile.dictionary().required()).isTrue();
        assertThat(mobile.dictionary().length()).isEqualTo(32);
        assertThat(result.references()).extracting(DescribeUseCase.DictionaryRef::code).contains("phone.mobile");
    }

    private ApplyUseCase applyUseCase() {
        return new ApplyUseCase(fixture.concepts, fixture.dictionaries, fixture.entities,
                fixture.changeRequests);
    }

    private MapUseCase.Command mapCommand() {
        return new MapUseCase.Command("customer", "1.1.0", "crm", TargetKind.TABLE, "customer",
                List.of(new MapUseCase.MappingCommand("customer.id", "id", null, null, null, Masking.NONE, false),
                        new MapUseCase.MappingCommand("customer.mobile", "mobile", 32, null, null,
                                Masking.PARTIAL, false)),
                List.of());
    }

    private static Map<String, Object> nicknameField() {
        return Map.of("code", "customer.nickname", "name", "昵称", "dictionaryCode", "basic.text",
                "required", false, "identity", false, "sensitivity", "PUBLIC");
    }
}
