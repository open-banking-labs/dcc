package cn.org.openbanking.dcc.domain.artifact;

import cn.org.openbanking.dcc.domain.shared.Code;

import java.util.List;
import java.util.UUID;

/** Persistence port for derived L4 carriers. Reads and deletes are tenant-scoped by the adapter. */
public interface ArtifactStore {

    Artifact save(Artifact artifact);

    /** Carriers whose {@code ref} belongs to the given application. */
    List<Artifact> findByApplication(Code applicationCode);

    void deleteByMaterialization(UUID materializationId);
}
