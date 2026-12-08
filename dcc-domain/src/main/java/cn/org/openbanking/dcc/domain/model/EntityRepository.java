package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.SemVer;

import java.util.List;
import java.util.Optional;

/** Persistence port for L2 aggregates. */
public interface EntityRepository extends ModelReferences {

    LogicalEntity save(LogicalEntity entity);

    Optional<LogicalEntity> find(Code code, SemVer version);

    Optional<LogicalEntity> findCurrent(Code code);

    /** All immutable versions of one logical entity, for the version list read model. */
    List<LogicalEntity> versions(Code code);

    List<LogicalEntity> search(String query, int limit);
}
