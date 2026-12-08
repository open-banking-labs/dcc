package cn.org.openbanking.dcc.infra.persistence.repo;

import cn.org.openbanking.dcc.infra.persistence.entity.DictionaryEnumValueEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DictionaryEnumJpaRepository extends JpaRepository<DictionaryEnumValueEntity, DictionaryEnumValueEntity.Key> {

    List<DictionaryEnumValueEntity> findByItemId(UUID itemId);

    void deleteByItemId(UUID itemId);
}
