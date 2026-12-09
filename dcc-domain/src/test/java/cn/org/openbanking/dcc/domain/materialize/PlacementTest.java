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
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/** P2a: placement is an immutable L3 value object, validated against the frozen entity projection. */
class PlacementTest {

    private static final Code CUSTOMER = new Code("customer");
    private static final Code ID = new Code("customer.id");
    private static final Code MOBILE = new Code("customer.mobile");
    private static final Code APPLICATION = new Code("crm");

    private final LogicalEntity entity = publishedEntity();

    @Test
    void shardingGeneratesOnePhysicalTablePerDatabaseAndTable() {
        TablePlacement placement = new TablePlacement(new Sharding(2, 2, ID), null);

        List<PhysicalTable> tables = placement.physicalTables(APPLICATION, "crm.customer");

        assertThat(tables).extracting(PhysicalTable::schema)
                .containsExactly("crm_0", "crm_0", "crm_1", "crm_1");
        assertThat(tables).extracting(PhysicalTable::name)
                .containsExactly("customer_0_0", "customer_0_1", "customer_1_0", "customer_1_1");
        assertThat(new Sharding(1, 1, ID).namePattern()).isEqualTo("{base}_{db}_{table}");
        assertThat(new Sharding(1, 1, ID, "t_{db}_{table}").physicalName("customer", 1, 2))
                .isEqualTo("t_1_2");
    }

    @Test
    void unshardedPlacementKeepsLogicalTargetName() {
        TablePlacement placement = new TablePlacement(null, Partitioning.hash(ID, 4));

        assertThat(placement.physicalTables(APPLICATION, "crm.customer"))
                .extracting(PhysicalTable::schema, PhysicalTable::name)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("crm", "customer"));
    }

    @Test
    void placementKeyFieldMustExistAndBeMapped() {
        DomainException unknown = catchThrowableOfType(() -> create(
                new TablePlacement(new Sharding(2, 2, new Code("customer.absent")), null)), DomainException.class);
        assertThat(unknown).isNotNull();
        assertThat(unknown.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);

        DomainException unmapped = catchThrowableOfType(() -> create(
                new TablePlacement(null, Partitioning.hash(MOBILE, 4))), DomainException.class);
        assertThat(unmapped).isNotNull();
        assertThat(unmapped.errorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
    }

    @Test
    void placementStructuralRulesAreEnforced() {
        assertThat(catchThrowableOfType(() -> new Sharding(0, 2, ID), ValidationFailedException.class)).isNotNull();
        assertThat(catchThrowableOfType(() -> new Sharding(2, 0, ID), ValidationFailedException.class)).isNotNull();
        assertThat(catchThrowableOfType(() -> new Sharding(2, 2, ID, "bad/{db}"), ValidationFailedException.class))
                .isNotNull();
        assertThat(catchThrowableOfType(() -> Partitioning.hash(ID, 0), ValidationFailedException.class)).isNotNull();
        assertThat(catchThrowableOfType(() -> Partitioning.range(ID, null, List.of()),
                ValidationFailedException.class)).isNotNull();
        assertThat(catchThrowableOfType(() -> Partitioning.list(ID, List.of()),
                ValidationFailedException.class)).isNotNull();
        assertThat(Partitioning.range(ID, "1 MONTH", List.of()).rangeBoundaries()).isEmpty();
        assertThat(Partitioning.range(ID, "100", List.of()).rangeBoundaries()).containsExactly("100");
    }

    private Materialization create(TablePlacement placement) {
        EntityReader reader = (code, version) -> code.equals(CUSTOMER) && version.equals(entity.version())
                ? Optional.of(entity) : Optional.empty();
        return Materialization.create(UUID.randomUUID(), CUSTOMER, entity.version(), APPLICATION,
                TargetKind.TABLE, "crm.customer", List.of(identityMapping()), List.of(new OmittedField(MOBILE, "无列")),
                placement, reader, (application, kind, name) -> false);
    }

    private static FieldMapping identityMapping() {
        return FieldMapping.of(ID, "id", null, null, null, Masking.NONE, false);
    }

    private LogicalEntity publishedEntity() {
        LogicalField id = LogicalField.dictionary(ID, "标识", new Code("basic.uuid"), true,
                null, null, null, true, Sensitivity.INTERNAL, null, references());
        LogicalField mobile = LogicalField.dictionary(MOBILE, "手机号", new Code("phone.mobile"), true,
                32, null, null, false, Sensitivity.CONFIDENTIAL, null, references());
        return LogicalEntity.create(UUID.randomUUID(), CUSTOMER, "客户实体", CUSTOMER, null,
                SemVer.parse("1.1.0"), null, List.of(id, mobile), references()).publish();
    }

    private ModelReferences references() {
        return new ModelReferences() {
            @Override
            public Optional<LifecycleStatus> conceptStatus(Code code) {
                return Optional.of(LifecycleStatus.ACTIVE);
            }

            @Override
            public Optional<DictionaryConstraint> dictionary(Code code) {
                if (code.value().equals("basic.uuid")) {
                    return Optional.of(new DictionaryConstraint(code, DataType.UUID, true, null, null, null,
                            Sensitivity.INTERNAL, LifecycleStatus.ACTIVE));
                }
                return Optional.of(new DictionaryConstraint(code, DataType.STRING, true, 32, null, null,
                        Sensitivity.CONFIDENTIAL, LifecycleStatus.ACTIVE));
            }

            @Override
            public Optional<EntityView> entity(Code code) {
                return Optional.empty();
            }
        };
    }
}
