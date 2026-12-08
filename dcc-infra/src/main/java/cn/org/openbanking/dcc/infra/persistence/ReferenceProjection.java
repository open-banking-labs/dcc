package cn.org.openbanking.dcc.infra.persistence;

import cn.org.openbanking.dcc.domain.catalog.Reference;
import cn.org.openbanking.dcc.domain.catalog.ReferenceKind;
import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.model.LogicalField;
import cn.org.openbanking.dcc.infra.persistence.entity.ReferenceEntity;
import cn.org.openbanking.dcc.infra.persistence.repo.ReferenceJpaRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Rebuilds ENTITY -&gt; DICTIONARY rows atomically with the entity version write. */
@Component
public class ReferenceProjection {

    public static final String DICTIONARY = "DICTIONARY";
    public static final String ENTITY = "ENTITY";

    private final ReferenceJpaRepository references;

    public ReferenceProjection(ReferenceJpaRepository references) {
        this.references = references;
    }

    @Transactional
    public void replaceEntityReferences(UUID tenantId, String entityCode, LogicalEntity entity) {
        references.deleteByTenantIdAndFromKindAndFromCode(tenantId, ENTITY, entityCode);
        references.flush();
        List<ReferenceEntity> rows = entity.fields().stream()
                .filter(field -> field.dictionaryCode() != null)
                .map(field -> new ReferenceEntity(UUID.randomUUID(), tenantId, ENTITY, entityCode,
                        field.code().value(), DICTIONARY, field.dictionaryCode().value()))
                .toList();
        references.saveAll(rows);
        references.flush();
    }

    public List<Reference> targets(UUID tenantId, String toKind, String toCode) {
        return references.findByTenantIdAndToKindAndToCode(tenantId, toKind, toCode).stream()
                .map(row -> new Reference(ReferenceKind.valueOf(row.getFromKind()), row.getFromCode(),
                        row.getFromField()))
                .toList();
    }
}
