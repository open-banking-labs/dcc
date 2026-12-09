package cn.org.openbanking.dcc.app.support;

import cn.org.openbanking.dcc.domain.catalog.Concept;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.EnumValue;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.SemVer;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.domain.shared.TenantId;

import java.util.List;
import java.util.UUID;

/** Shared published entity: customer 1.1.0 with an identity field and a dictionary-backed mobile field. */
public final class AppFixture {

    public final InMemoryPorts.Concepts concepts = new InMemoryPorts.Concepts();
    public final InMemoryPorts.Dictionaries dictionaries = new InMemoryPorts.Dictionaries();
    public final InMemoryPorts.Entities entities;
    public final InMemoryPorts.ReferenceCounts counts = new InMemoryPorts.ReferenceCounts();
    public final InMemoryPorts.Materializations materializations = new InMemoryPorts.Materializations();
    public final InMemoryPorts.FixedTenantProvider tenants =
            new InMemoryPorts.FixedTenantProvider(TenantId.of("11111111-1111-4111-8111-111111111111"));
    public final InMemoryPorts.Artifacts artifacts = new InMemoryPorts.Artifacts(tenants);
    public final InMemoryPorts.ChangeRequests changeRequests =
            new InMemoryPorts.ChangeRequests(UUID::randomUUID);
    public final InMemoryPorts.QualityRules qualityRules = new InMemoryPorts.QualityRules();
    public final InMemoryPorts.ChangeRequestReviews reviews = new InMemoryPorts.ChangeRequestReviews();
    public final InMemoryPorts.Audits audits = new InMemoryPorts.Audits();

    public final Code conceptCode = new Code("customer");
    public final Code idDictionary = new Code("basic.uuid");
    public final Code mobileDictionary = new Code("phone.mobile");
    public final Code textDictionary = new Code("basic.text");
    public final Code customerCode = new Code("customer");
    public final Code idField = new Code("customer.id");
    public final Code mobileField = new Code("customer.mobile");
    public final LogicalEntity published;

    public AppFixture() {
        entities = new InMemoryPorts.Entities(dictionaries);
        Concept concept = Concept.create(UUID.randomUUID(), conceptCode, "客户", "银行客户",
                List.of("client"), "retail", "owner", Sensitivity.INTERNAL, concepts);
        concepts.save(concept);
        concepts.save(concept.activate());
        entities.putConcept(conceptCode, LifecycleStatus.ACTIVE);

        dictionary(idDictionary, "标识", DataType.UUID, null, true, Sensitivity.INTERNAL);
        dictionary(mobileDictionary, "手机号", DataType.STRING, 32, true, Sensitivity.CONFIDENTIAL);
        dictionary(textDictionary, "昵称", DataType.STRING, 64, false, Sensitivity.PUBLIC);

        LogicalField id = LogicalField.dictionary(idField, "标识", idDictionary, true, null, null, null,
                true, Sensitivity.INTERNAL, null, entities);
        LogicalField mobile = LogicalField.dictionary(mobileField, "手机号", mobileDictionary, true, 32, null, null,
                false, Sensitivity.CONFIDENTIAL, null, entities);
        LogicalEntity entity = LogicalEntity.create(UUID.randomUUID(), customerCode, "客户实体", conceptCode, null,
                SemVer.parse("1.1.0"), null, List.of(id, mobile), entities);
        published = entity.publish();
        entities.save(published);
        counts.put(cn.org.openbanking.dcc.domain.catalog.ReferenceKind.ENTITY, mobileDictionary, 3);
    }

    private void dictionary(Code code, String name, DataType type, Integer length, boolean required,
                            Sensitivity sensitivity) {
        DictionaryItem item = DictionaryItem.create(UUID.randomUUID(), code, name, type, length,
                null, null, required, null, type == DataType.ENUM ? List.of(new EnumValue("A", "A")) : null,
                sensitivity, dictionaries);
        dictionaries.save(item);
        dictionaries.save(item.activate());
    }
}
