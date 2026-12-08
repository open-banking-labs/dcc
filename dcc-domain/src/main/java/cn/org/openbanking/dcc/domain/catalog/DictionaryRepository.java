package cn.org.openbanking.dcc.domain.catalog;

import java.util.List;

/** Write side of the dictionary store; read side is {@link DictionaryCatalog}. */
public interface DictionaryRepository extends DictionaryCatalog {

    DictionaryItem save(DictionaryItem item);

    List<DictionaryItem> search(String query, int limit);
}
