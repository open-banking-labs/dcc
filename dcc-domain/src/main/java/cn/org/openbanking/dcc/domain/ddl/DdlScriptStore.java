package cn.org.openbanking.dcc.domain.ddl;

import java.util.List;

/** Tenant-scoped persistence port for migration history; inserts are idempotent per version transition. */
public interface DdlScriptStore {

    /** Stores the script unless the same (application, target, entity, from, to) change already exists. */
    DdlScript save(DdlScript script);

    List<DdlScript> findByTarget(String applicationCode, String targetRef);

    List<DdlScript> findAll();
}
