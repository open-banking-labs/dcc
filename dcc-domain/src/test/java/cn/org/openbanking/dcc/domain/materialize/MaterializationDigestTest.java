package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class MaterializationDigestTest {

    private static final UUID BASE_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final Code CUSTOMER = new Code("customer");
    private static final Code APPLICATION = new Code("crm");
    private static final String TARGET = "crm_customer";

    @Test
    void digestIsStableAndIgnoresAggregateIdAndMappingOrder() {
        Materialization base = build(BASE_ID, baseDraft());
        String digest = MaterializationDigest.of(base);

        assertThat(digest).startsWith("sha256:").hasSize(71);
        assertThat(MaterializationDigest.of(build(UUID.randomUUID(), baseDraft()))).isEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID,
                baseDraft().withMappings(List.of(amountMapping(), mobileMapping(), idMapping()))))).isEqualTo(digest);
        assertThat(MaterializationHash.of(base).contentHash()).isEqualTo(digest);
        assertThat(MaterializationHash.of(base).ref()).isEqualTo("crm.crm_customer");
    }

    @Test
    void everyProjectionDimensionChangesTheDigest() {
        Draft base = baseDraft();
        String digest = MaterializationDigest.of(build(BASE_ID, base));

        assertThat(MaterializationDigest.of(build(BASE_ID, base.withEntityCode(new Code("customer2")))))
                .isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withEntityVersion(SemVer.parse("1.2.0")))))
                .isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withApplicationCode(new Code("crm2")))))
                .isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withTargetKind(TargetKind.API))))
                .isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withTargetName("crm_customer_2"))))
                .isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withDialect("MYSQL")))).isNotEqualTo(digest);

        TablePlacement placement = base.placement();
        Sharding sharding = placement.sharding();
        Partitioning partitioning = placement.partitioning();
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withPlacement(
                new TablePlacement(new Sharding(3, sharding.tableCountPerDatabase(), sharding.keyField(),
                        sharding.namePattern()), partitioning))))).isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withPlacement(
                new TablePlacement(new Sharding(sharding.databaseCount(), 5, sharding.keyField(),
                        sharding.namePattern()), partitioning))))).isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withPlacement(
                new TablePlacement(new Sharding(sharding.databaseCount(), sharding.tableCountPerDatabase(),
                        new Code("customer.mobile"), sharding.namePattern()), partitioning))))).isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withPlacement(
                new TablePlacement(new Sharding(sharding.databaseCount(), sharding.tableCountPerDatabase(),
                        sharding.keyField(), "{base}"), partitioning))))).isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withPlacement(
                new TablePlacement(sharding, Partitioning.hash(new Code("customer.id"), 16))))))
                .isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withPlacement(
                new TablePlacement(sharding, Partitioning.list(new Code("customer.id"), List.of("A", "B")))))))
                .isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withPlacement(null)))).isNotEqualTo(digest);

        assertThat(MaterializationDigest.of(build(BASE_ID, base.withMappings(List.of(
                idMapping(), mobileMapping("mobile2", 32, null, null, Masking.PARTIAL, false), amountMapping())))))
                .isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withMappings(List.of(
                idMapping(), mobileMapping("mobile", 33, null, null, Masking.PARTIAL, false), amountMapping())))))
                .isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withMappings(List.of(
                idMapping(), mobileMapping("mobile", 32, null, null, Masking.PARTIAL, false),
                amountMapping(19, 2)))))).isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withMappings(List.of(
                idMapping(), mobileMapping("mobile", 32, null, null, Masking.PARTIAL, false),
                amountMapping(18, 3)))))).isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withMappings(List.of(
                idMapping(), mobileMapping("mobile", 32, null, null, Masking.HASH, false), amountMapping())))))
                .isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withMappings(List.of(
                idMapping(), mobileMapping("mobile", 32, null, null, Masking.PARTIAL, true), amountMapping())))))
                .isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withMappings(List.of(
                idMapping(), mobileMapping("mobile", 32, null, null, Masking.PARTIAL, null), amountMapping())))))
                .isNotEqualTo(digest);

        assertThat(MaterializationDigest.of(build(BASE_ID,
                base.withOmitted(List.of(new OmittedField(new Code("customer.legacy"), "another reason"))))))
                .isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID,
                base.withOmitted(List.of(new OmittedField(new Code("customer.other"), "legacy has no column"))))))
                .isNotEqualTo(digest);
        assertThat(MaterializationDigest.of(build(BASE_ID, base.withOmitted(List.of())))).isNotEqualTo(digest);
    }

    private static Materialization build(UUID id, Draft draft) {
        return Materialization.restore(id, draft.entityCode(), draft.entityVersion(), draft.applicationCode(),
                draft.targetKind(), draft.targetName(), draft.mappings(), draft.omitted(), draft.placement(),
                draft.dialect());
    }

    private static Draft baseDraft() {
        return new Draft(CUSTOMER, SemVer.parse("1.1.0"), APPLICATION, TargetKind.TABLE, TARGET,
                List.of(idMapping(), mobileMapping(), amountMapping()), List.of(
                        new OmittedField(new Code("customer.legacy"), "legacy has no column")),
                new TablePlacement(new Sharding(2, 4, new Code("customer.id"), "{base}_{db}_{table}"),
                        Partitioning.hash(new Code("customer.id"), 8)),
                "POSTGRESQL");
    }

    private static FieldMapping idMapping() {
        return FieldMapping.of(new Code("customer.id"), "id", null, null, null, Masking.NONE, false);
    }

    private static FieldMapping mobileMapping() {
        return mobileMapping("mobile", 32, null, null, Masking.PARTIAL, false);
    }

    private static FieldMapping mobileMapping(String targetField, Integer length, Integer precision, Integer scale,
                                              Masking masking, Boolean nullable) {
        return FieldMapping.of(new Code("customer.mobile"), targetField, length, precision, scale, masking, nullable);
    }

    private static FieldMapping amountMapping() {
        return amountMapping(18, 2);
    }

    private static FieldMapping amountMapping(Integer precision, Integer scale) {
        return FieldMapping.of(new Code("customer.amount"), "amount", null, precision, scale, Masking.NONE, true);
    }

    private record Draft(Code entityCode, SemVer entityVersion, Code applicationCode, TargetKind targetKind,
                         String targetName, List<FieldMapping> mappings, List<OmittedField> omitted,
                         TablePlacement placement, String dialect) {

        Draft withEntityCode(Code value) {
            return new Draft(value, entityVersion, applicationCode, targetKind, targetName, mappings, omitted,
                    placement, dialect);
        }

        Draft withEntityVersion(SemVer value) {
            return new Draft(entityCode, value, applicationCode, targetKind, targetName, mappings, omitted,
                    placement, dialect);
        }

        Draft withApplicationCode(Code value) {
            return new Draft(entityCode, entityVersion, value, targetKind, targetName, mappings, omitted,
                    placement, dialect);
        }

        Draft withTargetKind(TargetKind value) {
            return new Draft(entityCode, entityVersion, applicationCode, value, targetName, mappings, omitted,
                    placement, dialect);
        }

        Draft withTargetName(String value) {
            return new Draft(entityCode, entityVersion, applicationCode, targetKind, value, mappings, omitted,
                    placement, dialect);
        }

        Draft withMappings(List<FieldMapping> value) {
            return new Draft(entityCode, entityVersion, applicationCode, targetKind, targetName, value, omitted,
                    placement, dialect);
        }

        Draft withOmitted(List<OmittedField> value) {
            return new Draft(entityCode, entityVersion, applicationCode, targetKind, targetName, mappings, value,
                    placement, dialect);
        }

        Draft withPlacement(TablePlacement value) {
            return new Draft(entityCode, entityVersion, applicationCode, targetKind, targetName, mappings, omitted,
                    value, dialect);
        }

        Draft withDialect(String value) {
            return new Draft(entityCode, entityVersion, applicationCode, targetKind, targetName, mappings, omitted,
                    placement, value);
        }
    }
}
