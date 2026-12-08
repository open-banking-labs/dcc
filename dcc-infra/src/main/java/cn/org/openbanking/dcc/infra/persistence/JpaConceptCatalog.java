package cn.org.openbanking.dcc.infra.persistence;

import cn.org.openbanking.dcc.domain.catalog.Concept;
import cn.org.openbanking.dcc.domain.catalog.ConceptRepository;
import cn.org.openbanking.dcc.domain.catalog.Reference;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.infra.persistence.entity.ConceptAliasEntity;
import cn.org.openbanking.dcc.infra.persistence.entity.ConceptEntity;
import cn.org.openbanking.dcc.infra.persistence.mapper.CatalogMapper;
import cn.org.openbanking.dcc.infra.persistence.repo.ConceptAliasJpaRepository;
import cn.org.openbanking.dcc.infra.persistence.repo.ConceptJpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JpaConceptCatalog implements ConceptRepository {

    private final ConceptJpaRepository concepts;
    private final ConceptAliasJpaRepository aliases;
    private final ReferenceProjection references;
    private final TenantProvider tenants;

    public JpaConceptCatalog(ConceptJpaRepository concepts, ConceptAliasJpaRepository aliases,
                             ReferenceProjection references, TenantProvider tenants) {
        this.concepts = concepts;
        this.aliases = aliases;
        this.references = references;
        this.tenants = tenants;
    }

    @Override
    public Optional<Concept> findByCode(Code code) {
        UUID tenantId = tenants.current().value();
        return concepts.findByTenantIdAndCode(tenantId, code.value()).map(row -> toDomain(tenantId, row));
    }

    @Override
    public Optional<Concept> findByAlias(String normalizedAlias) {
        UUID tenantId = tenants.current().value();
        String alias = normalizedAlias.trim().toLowerCase(Locale.ROOT);
        return aliases.findByTenantIdAndAlias(tenantId, alias)
                .flatMap(row -> concepts.findByIdAndTenantId(row.getConceptId(), tenantId))
                .map(row -> toDomain(tenantId, row));
    }

    @Override
    public List<Reference> referencesOf(Code conceptCode) {
        return references.targets(tenants.current().value(), "CONCEPT", conceptCode.value());
    }

    @Override
    public List<Concept> search(String query, int limit) {
        UUID tenantId = tenants.current().value();
        return SearchSupport.rank(query, concepts.findAllByTenantId(tenantId), limit,
                row -> row.getCode(), row -> row.getName(), row -> row.getDefinition(),
                row -> String.join(" ", aliases.findByTenantIdAndConceptId(tenantId, row.getId()).stream()
                        .map(ConceptAliasEntity::getAlias).toList()))
                .stream()
                .map(row -> toDomain(tenantId, row))
                .toList();
    }

    @Transactional
    public Concept save(Concept concept) {
        UUID tenantId = tenants.current().value();
        ConceptEntity row = concepts.findByTenantIdAndCode(tenantId, concept.code().value()).orElse(null);
        if (row == null) {
            row = new ConceptEntity(concept.id(), tenantId, concept.code().value(), concept.name(),
                    concept.definition(), concept.domainCode(), concept.owner(), concept.sensitivity().name(),
                    concept.status().name());
        } else {
            row.setName(concept.name());
            row.setDefinition(concept.definition());
            row.setDomainCode(concept.domainCode());
            row.setOwner(concept.owner());
            row.setSensitivity(concept.sensitivity().name());
            row.setStatus(concept.status().name());
        }
        concepts.saveAndFlush(row);

        UUID conceptId = row.getId();
        aliases.deleteByTenantIdAndConceptId(tenantId, conceptId);
        aliases.flush();
        aliases.saveAll(concept.aliases().stream()
                .map(alias -> new ConceptAliasEntity(tenantId, conceptId, alias))
                .toList());
        aliases.flush();
        return toDomain(tenantId, row);
    }

    private Concept toDomain(UUID tenantId, ConceptEntity row) {
        List<String> values = aliases.findByTenantIdAndConceptId(tenantId, row.getId()).stream()
                .map(ConceptAliasEntity::getAlias)
                .toList();
        return CatalogMapper.concept(row, values);
    }
}
