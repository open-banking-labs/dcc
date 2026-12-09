package cn.org.openbanking.dcc.domain.export;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for export jobs; implementations scope every read to the current tenant. */
public interface ExportJobStore {

    ExportJob save(ExportJob job);

    Optional<ExportJob> findById(UUID id);

    List<ExportJob> findAll();
}
