package cn.org.openbanking.dcc.domain.catalog;

import cn.org.openbanking.dcc.domain.shared.Code;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Test double: keeps catalog state in memory, no persistence or IO involved. */
final class InMemoryConceptCatalog implements ConceptCatalog {

    private final Map<String, Concept> concepts = new LinkedHashMap<>();
    private final Map<String, List<Reference>> references = new LinkedHashMap<>();

    void add(Concept concept) {
        concepts.put(concept.code().value(), concept);
    }

    void addReferences(Code code, List<Reference> refs) {
        references.put(code.value(), List.copyOf(refs));
    }

    @Override
    public Optional<Concept> findByCode(Code code) {
        return Optional.ofNullable(concepts.get(code.value()));
    }

    @Override
    public Optional<Concept> findByAlias(String normalizedAlias) {
        String needle = normalizedAlias.toLowerCase(Locale.ROOT);
        return concepts.values().stream()
                .filter(concept -> concept.aliases().stream().anyMatch(alias -> alias.equalsIgnoreCase(needle)))
                .findFirst();
    }

    @Override
    public List<Reference> referencesOf(Code conceptCode) {
        return new ArrayList<>(references.getOrDefault(conceptCode.value(), List.of()));
    }
}
