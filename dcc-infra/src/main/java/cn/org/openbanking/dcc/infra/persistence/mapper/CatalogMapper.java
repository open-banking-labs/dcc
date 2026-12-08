package cn.org.openbanking.dcc.infra.persistence.mapper;

import cn.org.openbanking.dcc.domain.catalog.Concept;
import cn.org.openbanking.dcc.domain.catalog.DictionaryItem;
import cn.org.openbanking.dcc.domain.catalog.EnumValue;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;
import cn.org.openbanking.dcc.infra.persistence.entity.ConceptEntity;
import cn.org.openbanking.dcc.infra.persistence.entity.DictionaryEnumValueEntity;
import cn.org.openbanking.dcc.infra.persistence.entity.DictionaryItemEntity;

import java.util.List;

/** Maps mutable L1 rows back to immutable domain aggregates (restore factories re-check invariants). */
public final class CatalogMapper {

    private CatalogMapper() {
    }

    public static Concept concept(ConceptEntity row, List<String> aliases) {
        return Concept.restore(row.getId(), new Code(row.getCode()), row.getName(), row.getDefinition(), aliases,
                row.getDomainCode(), row.getOwner(), Sensitivity.valueOf(row.getSensitivity()),
                LifecycleStatus.valueOf(row.getStatus()));
    }

    public static DictionaryItem dictionary(DictionaryItemEntity row, List<DictionaryEnumValueEntity> values) {
        List<EnumValue> enumValues = values.stream()
                .sorted(java.util.Comparator.comparingInt(DictionaryEnumValueEntity::getSortOrder))
                .map(value -> new EnumValue(value.getCode(), value.getLabel()))
                .toList();
        return DictionaryItem.restore(row.getId(), new Code(row.getCode()), row.getName(),
                DataType.valueOf(row.getDataType()), row.getLength(), row.getPrecision(), row.getScale(),
                row.isRequired(), row.getPattern(), enumValues, Sensitivity.valueOf(row.getSensitivity()),
                LifecycleStatus.valueOf(row.getStatus()));
    }
}
