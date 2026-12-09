package cn.org.openbanking.dcc.domain.governance;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Read and decision-persistence port for change requests awaiting or carrying a decision. */
public interface ChangeRequestReviewStore {

    Optional<ChangeRequest> find(UUID id);

    /** All requests, or only the requested status when it is not null. */
    List<ChangeRequest> findAll(ChangeRequestStatus status);

    void save(ChangeRequest request);
}
