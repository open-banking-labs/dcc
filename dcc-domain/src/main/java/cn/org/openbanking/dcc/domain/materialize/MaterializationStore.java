package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.shared.Code;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for L3 aggregates; uniqueness check is inherited from {@link MaterializationRepository}. */
public interface MaterializationStore extends MaterializationRepository {

    Materialization save(Materialization materialization);

    /** Rewrites an existing projection in place; the target triple stays unique. */
    Materialization update(Materialization materialization);

    Optional<Materialization> findByTarget(Code applicationCode, TargetKind targetKind, String targetName);

    Optional<Materialization> findById(UUID id);

    List<Materialization> findByApplication(Code applicationCode);

    /** All materializations of the current tenant. */
    List<Materialization> findAll();
}
