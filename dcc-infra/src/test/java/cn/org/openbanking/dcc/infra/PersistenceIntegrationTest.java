package cn.org.openbanking.dcc.infra;

import cn.org.openbanking.dcc.domain.catalog.Concept;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.Reference;
import cn.org.openbanking.dcc.domain.catalog.ReferenceKind;
import cn.org.openbanking.dcc.domain.materialize.FieldMapping;
import cn.org.openbanking.dcc.domain.materialize.Masking;
import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationDigest;
import cn.org.openbanking.dcc.domain.materialize.TargetKind;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.platform.Invoice;
import cn.org.openbanking.dcc.domain.platform.InvoiceLine;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.domain.shared.ValidationFailedException;
import cn.org.openbanking.dcc.infra.PersistenceTestApplication.FixedTenantProvider;
import cn.org.openbanking.dcc.infra.persistence.JpaConceptCatalog;
import cn.org.openbanking.dcc.infra.persistence.JpaDictionaryCatalog;
import cn.org.openbanking.dcc.infra.persistence.JpaEntityRepository;
import cn.org.openbanking.dcc.infra.persistence.JpaMaterializationRepository;
import cn.org.openbanking.dcc.infra.persistence.JdbcPlatformStore;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** S-01..S-04 and S-06 against H2 in PostgreSQL mode, using the real Flyway schema. */
@SpringBootTest
class PersistenceIntegrationTest {

    @Autowired
    private JpaConceptCatalog concepts;

    @Autowired
    private JpaDictionaryCatalog dictionaries;

    @Autowired
    private JpaEntityRepository entities;

    @Autowired
    private JpaMaterializationRepository materializations;

    @Autowired
    private FixedTenantProvider tenants;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JdbcPlatformStore platformStore;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void resetTenant() {
        tenants.set(FixedTenantProvider.TENANT_A);
    }

    @Test
    void s01_conceptRoundTripKeepsFieldsAliasesAndDraftStatus() {
        Code code = new Code("customer.s01");
        Concept concept = Concept.create(UUID.randomUUID(), code, "Customer", "A bank customer",
                List.of("Client.S01", "cust.s01"), "retail", "owner", Sensitivity.CONFIDENTIAL, concepts);
        concepts.save(concept);

        Concept found = concepts.findByCode(code).orElseThrow();
        assertThat(found.name()).isEqualTo("Customer");
        assertThat(found.definition()).isEqualTo("A bank customer");
        assertThat(found.aliases()).containsExactly("client.s01", "cust.s01");
        assertThat(found.domainCode()).isEqualTo("retail");
        assertThat(found.sensitivity()).isEqualTo(Sensitivity.CONFIDENTIAL);
        assertThat(found.status()).isEqualTo(LifecycleStatus.DRAFT);
        assertThat(concepts.findByAlias("CLIENT.S01").orElseThrow().id()).isEqualTo(found.id());
    }

    @Test
    void s02_identicalContentDoesNotCreateAnotherVersion() {
        Fixture fixture = fixture("s02");
        entities.save(fixture.entity());

        assertThat(versionCount(fixture.entity())).isEqualTo(1);
        assertThat(currentVersion(fixture.entity())).isEqualTo("1.1.0");
        assertThat(entities.read(fixture.entity().code(), SemVer.parse("1.1.0"))).isPresent();
    }

    @Test
    void statusChangeOnlyUpdatesLogicalEntityRowAndKeepsVersionSnapshot() {
        Fixture fixture = fixture("snapshot");
        LogicalEntity draft = fixture.entity();
        entities.save(draft);
        UUID entityId = entityId(draft);
        String contentBefore = versionValue(entityId, "content");
        String hashBefore = versionValue(entityId, "content_hash");
        String statusBefore = versionValue(entityId, "status");

        entities.save(draft.publish());

        assertThat(versionCount(draft)).isEqualTo(1);
        assertThat(versionValue(entityId, "content")).isEqualTo(contentBefore);
        assertThat(versionValue(entityId, "content_hash")).isEqualTo(hashBefore);
        assertThat(versionValue(entityId, "status")).isEqualTo(statusBefore);
        assertThat(jdbc.queryForObject("select status from logical_entity where id = ?", String.class, entityId))
                .isEqualTo("ACTIVE");
        assertThat(entities.read(draft.code(), draft.version()).orElseThrow().status())
                .isEqualTo(LifecycleStatus.ACTIVE);
    }

    @Test
    void s03_readsRequestedVersionAndRejectsTamperedHash() {
        Fixture fixture = fixture("s03");
        LogicalEntity original = fixture.entity();
        LogicalEntity next = original.addField(LogicalField.derived(new Code("age"), "Age", DataType.INTEGER,
                "2026 - birthYear", false, null, null, null, Sensitivity.INTERNAL, null)).entity();
        entities.save(next);

        LogicalEntity old = entities.read(original.code(), SemVer.parse("1.1.0")).orElseThrow();
        assertThat(old.version()).isEqualTo(SemVer.parse("1.1.0"));
        assertThat(old.contentHash()).isEqualTo(original.contentHash());
        assertThat(old.fields()).hasSize(2);
        LogicalEntity newer = entities.read(original.code(), SemVer.parse("1.2.0")).orElseThrow();
        assertThat(newer.contentHash()).isEqualTo(next.contentHash());
        assertThat(newer.fields()).hasSize(3);

        jdbc.update("update logical_entity_version set content_hash = ? where entity_id = ? and version = '1.1.0'",
                "deadbeef", entityId(original));
        entityManager.clear();
        assertThatThrownBy(() -> entities.read(original.code(), SemVer.parse("1.1.0")))
                .isInstanceOf(ValidationFailedException.class);
    }

    @Test
    void s04_savingEntityRebuildsEntityToDictionaryReference() {
        Fixture fixture = fixture("s04");
        entities.save(fixture.entity());

        assertThat(dictionaries.referencesOf(fixture.mobileDictionary().code()))
                .containsExactly(new Reference(ReferenceKind.ENTITY, "customer.s04", "mobile"));
        Integer count = jdbc.queryForObject("""
                select count(*) from reference where tenant_id = ? and from_kind = 'ENTITY'
                and from_code = ? and from_field = 'mobile' and to_kind = 'DICTIONARY' and to_code = ?
                """, Integer.class, FixedTenantProvider.TENANT_A.value(), "customer.s04",
                fixture.mobileDictionary().code().value());
        assertThat(count).isEqualTo(1);
    }

    @Test
    void s06_tenantBseesNoneOfTenantAsRows() {
        Fixture fixture = fixture("s06");
        entities.save(fixture.entity());

        tenants.set(FixedTenantProvider.TENANT_B);
        assertThat(concepts.findByCode(fixture.concept().code())).isEmpty();
        assertThat(concepts.findByAlias("alias.s06")).isEmpty();
        assertThat(dictionaries.findByCode(fixture.mobileDictionary().code())).isEmpty();
        assertThat(dictionaries.referencesOf(fixture.mobileDictionary().code())).isEmpty();
        assertThat(entities.conceptStatus(fixture.concept().code())).isEmpty();
        assertThat(entities.dictionary(fixture.mobileDictionary().code())).isEmpty();
        assertThat(entities.entity(fixture.entity().code())).isEmpty();
        assertThat(entities.read(fixture.entity().code(), SemVer.parse("1.1.0"))).isEmpty();
        assertThat(materializations.exists(new Code("app.s06"), TargetKind.TABLE, "t_s06")).isFalse();

        tenants.set(FixedTenantProvider.TENANT_A);
        assertThat(concepts.findByCode(fixture.concept().code())).isPresent();
        assertThat(entities.read(fixture.entity().code(), SemVer.parse("1.1.0"))).isPresent();
    }

    @Test
    void invoiceLookupIsTenantScopedAndMarkPaidPersists() {
        String tenantA = "pay.a." + UUID.randomUUID().toString().substring(0, 8);
        String tenantB = "pay.b." + UUID.randomUUID().toString().substring(0, 8);
        platformStore.createTenant(tenantA, "A", "free");
        platformStore.createTenant(tenantB, "B", "free");
        Invoice invoice = new Invoice(UUID.randomUUID(), tenantA, "2026-12",
                List.of(InvoiceLine.of("subscription", 1, 9900)), 9900, "ISSUED");
        platformStore.saveInvoice(invoice);

        assertThat(platformStore.findInvoice(tenantA, invoice.id())).contains(invoice);
        assertThat(platformStore.findInvoice(tenantB, invoice.id())).isEmpty();

        platformStore.claim(tenantA, invoice.id());
        platformStore.markPaid(invoice.id());
        assertThat(platformStore.findInvoice(tenantA, invoice.id()).orElseThrow().status()).isEqualTo("PAID");
    }

    @Test
    void materializationPortsReadThePublishedSnapshot() {
        Fixture fixture = fixture("mat");
        LogicalEntity published = fixture.entity().publish();
        entities.save(published);

        Materialization materialization = Materialization.create(UUID.randomUUID(), published.code(),
                published.version(), new Code("app.mat"), TargetKind.TABLE, "t_customer_mat",
                List.of(FieldMapping.of(new Code("id"), "id", null, null, null, Masking.NONE, false),
                        FieldMapping.of(new Code("mobile"), "mobile", null, null, null, Masking.HASH, false)),
                List.of(), null, "MYSQL", entities, materializations);
        materializations.save(materialization);

        assertThat(materializations.exists(new Code("app.mat"), TargetKind.TABLE, "t_customer_mat")).isTrue();
        assertThat(materializations.findById(materialization.id()).orElseThrow().dialectCode())
                .isEqualTo("MYSQL");
        assertThat(jdbc.queryForObject("select content_hash from materialization where id = ?",
                String.class, materialization.id())).isEqualTo(MaterializationDigest.of(materialization));
        assertThat(entities.read(published.code(), published.version()).orElseThrow().status())
                .isEqualTo(LifecycleStatus.ACTIVE);
    }

    private Fixture fixture(String suffix) {
        Code conceptCode = new Code("customer." + suffix);
        Concept concept = Concept.create(UUID.randomUUID(), conceptCode, "Customer", "Concept " + suffix,
                List.of("alias." + suffix), null, "owner", Sensitivity.INTERNAL, concepts);
        concepts.save(concept);
        Concept active = concept.activate();
        concepts.save(active);

        DictionaryItem idDictionary = dictionary("customer.id." + suffix, true);
        DictionaryItem mobileDictionary = dictionary("phone.mobile." + suffix, false);
        LogicalField idField = LogicalField.dictionary(new Code("id"), "ID", idDictionary.code(), true,
                null, null, null, true, Sensitivity.INTERNAL, null, entities);
        LogicalField mobileField = LogicalField.dictionary(new Code("mobile"), "Mobile", mobileDictionary.code(),
                false, null, null, null, false, Sensitivity.INTERNAL, null, entities);
        LogicalEntity entity = LogicalEntity.create(UUID.randomUUID(), conceptCode, "Customer", active.code(), null,
                SemVer.parse("1.1.0"), null, List.of(idField, mobileField), entities);
        entities.save(entity);
        return new Fixture(active, idDictionary, mobileDictionary, entity);
    }

    private DictionaryItem dictionary(String code, boolean required) {
        DictionaryItem item = DictionaryItem.create(UUID.randomUUID(), new Code(code), "Dictionary " + code,
                DataType.STRING, 64, null, null, required, null, null, Sensitivity.INTERNAL, dictionaries);
        dictionaries.save(item);
        DictionaryItem active = item.activate();
        dictionaries.save(active);
        return active;
    }

    private int versionCount(LogicalEntity entity) {
        return jdbc.queryForObject("""
                select count(*) from logical_entity_version v join logical_entity e on e.id = v.entity_id
                where e.tenant_id = ? and e.code = ?
                """, Integer.class, FixedTenantProvider.TENANT_A.value(), entity.code().value());
    }

    private String currentVersion(LogicalEntity entity) {
        return jdbc.queryForObject("select current_version from logical_entity where tenant_id = ? and code = ?",
                String.class, FixedTenantProvider.TENANT_A.value(), entity.code().value());
    }

    private UUID entityId(LogicalEntity entity) {
        return jdbc.queryForObject("select id from logical_entity where tenant_id = ? and code = ?", UUID.class,
                FixedTenantProvider.TENANT_A.value(), entity.code().value());
    }

    private String versionValue(UUID entityId, String column) {
        return jdbc.queryForObject("select " + column
                + " from logical_entity_version where entity_id = ? and version = '1.1.0'", String.class, entityId);
    }

    private record Fixture(Concept concept, DictionaryItem idDictionary, DictionaryItem mobileDictionary,
                           LogicalEntity entity) {
    }
}
