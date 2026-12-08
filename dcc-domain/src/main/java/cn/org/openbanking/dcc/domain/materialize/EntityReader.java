package cn.org.openbanking.dcc.domain.materialize;

import cn.org.openbanking.dcc.domain.model.LogicalEntity;
import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.SemVer;

import java.util.Optional;

/** Read-only upstream port for the frozen L2 entity version being materialized. */
@FunctionalInterface
public interface EntityReader {

    Optional<LogicalEntity> read(Code entityCode, SemVer entityVersion);
}
