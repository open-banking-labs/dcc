package cn.org.openbanking.dcc.domain.catalog;

import java.util.List;

/** Write side of the concept store; read side is {@link ConceptCatalog}. */
public interface ConceptRepository extends ConceptCatalog {

    Concept save(Concept concept);

    List<Concept> search(String query, int limit);
}
