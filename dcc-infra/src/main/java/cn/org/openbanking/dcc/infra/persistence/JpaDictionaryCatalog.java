package cn.org.openbanking.dcc.infra.persistence;

import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.DictionaryRepository;
import cn.org.openbanking.dcc.domain.catalog.Reference;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.TenantProvider;
import cn.org.openbanking.dcc.infra.persistence.entity.DictionaryEnumValueEntity;
import cn.org.openbanking.dcc.infra.persistence.entity.DictionaryItemEntity;
import cn.org.openbanking.dcc.infra.persistence.mapper.CatalogMapper;
import cn.org.openbanking.dcc.infra.persistence.repo.DictionaryEnumJpaRepository;
import cn.org.openbanking.dcc.infra.persistence.repo.DictionaryJpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JpaDictionaryCatalog implements DictionaryRepository {

    private final DictionaryJpaRepository dictionaries;
    private final DictionaryEnumJpaRepository enumValues;
    private final ReferenceProjection references;
    private final TenantProvider tenants;

    public JpaDictionaryCatalog(DictionaryJpaRepository dictionaries, DictionaryEnumJpaRepository enumValues,
                                ReferenceProjection references, TenantProvider tenants) {
        this.dictionaries = dictionaries;
        this.enumValues = enumValues;
        this.references = references;
        this.tenants = tenants;
    }

    @Override
    public Optional<DictionaryItem> findByCode(Code code) {
        return dictionaries.findByTenantIdAndCode(tenants.current().value(), code.value())
                .map(this::toDomain);
    }

    @Override
    public List<Reference> referencesOf(Code dictionaryCode) {
        return references.targets(tenants.current().value(), ReferenceProjection.DICTIONARY, dictionaryCode.value());
    }

    @Override
    public List<DictionaryItem> search(String query, int limit) {
        return SearchSupport.rank(query, dictionaries.findAllByTenantId(tenants.current().value()), limit,
                row -> row.getCode(), row -> row.getName(), row -> row.getPattern())
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Transactional
    public DictionaryItem save(DictionaryItem item) {
        UUID tenantId = tenants.current().value();
        DictionaryItemEntity row = dictionaries.findByTenantIdAndCode(tenantId, item.code().value()).orElse(null);
        if (row == null) {
            row = new DictionaryItemEntity(item.id(), tenantId, item.code().value(), item.name(),
                    item.dataType().name(), item.length(), item.precision(), item.scale(), item.required(),
                    item.pattern(), item.sensitivity().name(), item.status().name());
        } else {
            row.setName(item.name());
            row.setDataType(item.dataType().name());
            row.setLength(item.length());
            row.setPrecision(item.precision());
            row.setScale(item.scale());
            row.setRequired(item.required());
            row.setPattern(item.pattern());
            row.setSensitivity(item.sensitivity().name());
            row.setStatus(item.status().name());
        }
        dictionaries.saveAndFlush(row);

        enumValues.deleteByItemId(row.getId());
        enumValues.flush();
        List<DictionaryEnumValueEntity> values = new java.util.ArrayList<>();
        for (int i = 0; i < item.enumValues().size(); i++) {
            var value = item.enumValues().get(i);
            values.add(new DictionaryEnumValueEntity(row.getId(), value.code(), value.label(), i));
        }
        enumValues.saveAll(values);
        enumValues.flush();
        return toDomain(row);
    }

    private DictionaryItem toDomain(DictionaryItemEntity row) {
        return CatalogMapper.dictionary(row, enumValues.findByItemId(row.getId()));
    }
}
