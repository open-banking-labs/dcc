package cn.org.openbanking.dcc.domain.catalog;

import cn.org.openbanking.dcc.domain.shared.Code;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Test double: keeps catalog state in memory, no persistence or IO involved. */
final class InMemoryDictionaryCatalog implements DictionaryCatalog {

    private final Map<String, DictionaryItem> items = new LinkedHashMap<>();
    private final Map<String, List<Reference>> references = new LinkedHashMap<>();

    void add(DictionaryItem item) {
        items.put(item.code().value(), item);
    }

    void addReferences(Code code, List<Reference> refs) {
        references.put(code.value(), List.copyOf(refs));
    }

    @Override
    public Optional<DictionaryItem> findByCode(Code code) {
        return Optional.ofNullable(items.get(code.value()));
    }

    @Override
    public List<Reference> referencesOf(Code dictionaryCode) {
        return new ArrayList<>(references.getOrDefault(dictionaryCode.value(), List.of()));
    }
}
