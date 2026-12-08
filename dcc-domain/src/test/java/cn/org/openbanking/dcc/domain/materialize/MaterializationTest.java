package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.model.DictionaryConstraint;
import cn.org.openbanking.dcc.domain.model.EntityView;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.model.ModelReferences;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class MaterializationTest {

    private static final Code CUSTOMER = new Code("customer");
    private static final Code ID_FIELD = new Code("customer.id");
    private static final Code MOBILE_FIELD = new Code("customer.mobile");
    private static final Code APPLICATION = new Code("crm");
    private static final TargetKind TARGET_KIND = TargetKind.TABLE;
    private static final String TARGET_NAME = "crm_customer";

    private final ModelReferences references = new ModelReferences() {
        @Override
        public Optional<LifecycleStatus> conceptStatus(Code conceptCode) {
            return Optional.of(LifecycleStatus.ACTIVE);
        }

        @Override
        public Optional<DictionaryConstraint> dictionary(Code dictionaryCode) {
            if (dictionaryCode.value().equals("basic.uuid")) {
                return Optional.of(new DictionaryConstraint(dictionaryCode, DataType.UUID, true, null, null, null,
                        Sensitivity.INTERNAL, LifecycleStatus.ACTIVE));
            }
            if (dictionaryCode.value().equals("phone.mobile")) {
                return Optional.of(new DictionaryConstraint(dictionaryCode, DataType.STRING, true, 32, null, null,
                        Sensitivity.CONFIDENTIAL, LifecycleStatus.ACTIVE));
            }
            return Optional.empty();
        }

        @Override
        public Optional<EntityView> entity(Code entityCode) {
            return Optional.empty();
        }
    };

    private final LogicalEntity entity = publishedEntity();

    @Test
    void s10_rejectsUnmappedRequiredField() {
        DomainException error = catchThrowableOfType(
                () -> create(List.of(identityMapping()), List.of()), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.REQUIRED_FIELD_UNMAPPED);
        assertThat(error.details()).containsEntry("fieldCode", MOBILE_FIELD.value());
    }

    @Test
    void s10_acceptsRequiredFieldOmittedWithReason() {
        Materialization materialization = create(List.of(identityMapping()),
                List.of(new OmittedField(MOBILE_FIELD, "目标表没有手机号列")));

        assertThat(materialization.omits(MOBILE_FIELD)).isTrue();
        assertThat(materialization.fieldMappings()).hasSize(1);
    }

    @Test
    void s11_rejectsSensitiveFieldWithoutMasking() {
        DomainException error = catchThrowableOfType(
                () -> create(mappings(Masking.NONE, false), List.of()), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.MASKING_MISSING);
        assertThat(error.details()).containsEntry("fieldCode", MOBILE_FIELD.value());
    }

    @Test
    void s11_acceptsMaskedSensitiveField() {
        Materialization materialization = create(mappings(), List.of());

        assertThat(materialization.maps(MOBILE_FIELD)).isTrue();
        assertThat(materialization.fieldMappings()).extracting(FieldMapping::masking).contains(Masking.PARTIAL);
    }

    @Test
    void duplicateTargetIsRejected() {
        MaterializationRepository occupied = (application, kind, name) -> true;

        DomainException error = catchThrowableOfType(
                () -> create(mappings(), List.of(), occupied, entity), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.TARGET_DUPLICATE);
    }

    @Test
    void narrowedTargetTypeIsRejected() {
        List<FieldMapping> narrowed = List.of(identityMapping(),
                FieldMapping.of(MOBILE_FIELD, "mobile", 16, null, null, Masking.PARTIAL, false));

        DomainException error = catchThrowableOfType(() -> create(narrowed, List.of()), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.TARGET_TYPE_NARROWED);
        assertThat(error.details()).containsEntry("constraint", "length");
    }

    @Test
    void identityFieldMustBeMapped() {
        List<FieldMapping> withoutIdentity = List.of(
                FieldMapping.of(MOBILE_FIELD, "mobile", 32, null, null, Masking.PARTIAL, false));

        DomainException error = catchThrowableOfType(
                () -> create(withoutIdentity, List.of(new OmittedField(ID_FIELD, "目标表无此列"))),
                DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.REQUIRED_FIELD_UNMAPPED);
        assertThat(error.details()).containsEntry("fieldCode", ID_FIELD.value());
    }

    @Test
    void requiredFieldCannotBeNullable() {
        DomainException error = catchThrowableOfType(
                () -> create(mappings(Masking.PARTIAL, true), List.of()), DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.CONSTRAINT_LOOSER);
    }

    @Test
    void deprecatedEntityVersionCannotBeMaterialized() {
        DomainException error = catchThrowableOfType(
                () -> create(mappings(), List.of(), (application, kind, name) -> false,
                        publishedEntity().deprecate()),
                DomainException.class);

        assertThat(error).isNotNull();
        assertThat(error.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void draftEntityVersionCanBeMaterialized() {
        Materialization materialization = create(mappings(), List.of(), (application, kind, name) -> false,
                draftEntity());

        assertThat(materialization).isNotNull();
    }

    private Materialization create(List<FieldMapping> fieldMappings, List<OmittedField> omittedFields) {
        return create(fieldMappings, omittedFields, (application, kind, name) -> false, entity);
    }

    private Materialization create(List<FieldMapping> fieldMappings, List<OmittedField> omittedFields,
                                   MaterializationRepository repository, LogicalEntity source) {
        EntityReader reader = (code, version) -> code.equals(source.code()) && version.equals(source.version())
                ? Optional.of(source) : Optional.empty();
        return Materialization.create(UUID.randomUUID(), CUSTOMER, source.version(), APPLICATION, TARGET_KIND,
                TARGET_NAME, fieldMappings, omittedFields, reader, repository);
    }

    private List<FieldMapping> mappings() {
        return mappings(Masking.PARTIAL, false);
    }

    private List<FieldMapping> mappings(Masking mobileMasking, Boolean mobileNullable) {
        return List.of(identityMapping(),
                FieldMapping.of(MOBILE_FIELD, "mobile", 32, null, null, mobileMasking, mobileNullable));
    }

    private FieldMapping identityMapping() {
        return FieldMapping.of(ID_FIELD, "id", null, null, null, Masking.NONE, false);
    }

    private LogicalEntity publishedEntity() {
        return draftEntity().publish();
    }

    private LogicalEntity draftEntity() {
        LogicalField id = LogicalField.dictionary(ID_FIELD, "标识", new Code("basic.uuid"), true,
                null, null, null, true, Sensitivity.INTERNAL, null, references);
        LogicalField mobile = LogicalField.dictionary(MOBILE_FIELD, "手机号", new Code("phone.mobile"), true,
                32, null, null, false, Sensitivity.CONFIDENTIAL, null, references);
        return LogicalEntity.create(UUID.randomUUID(), CUSTOMER, "客户实体", new Code("customer"), null,
                SemVer.parse("1.1.0"), null, List.of(id, mobile), references);
    }
}
