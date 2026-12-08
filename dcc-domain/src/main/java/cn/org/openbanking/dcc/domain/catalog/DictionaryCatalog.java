package cn.org.openbanking.dcc.domain.catalog;

import cn.org.openbanking.dcc.domain.shared.Code;

import java.util.List;
import java.util.Optional;

/** Read-only ports used by DictionaryItem invariants; implemented outside the domain layer. */
public interface DictionaryCatalog {

    Optional<DictionaryItem> findByCode(Code code);

    List<Reference> referencesOf(Code dictionaryCode);
}
