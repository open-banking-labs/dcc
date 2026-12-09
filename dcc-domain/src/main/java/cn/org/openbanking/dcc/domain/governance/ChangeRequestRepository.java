package cn.org.openbanking.dcc.domain.governance;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChangeRequestRepository {

    ChangeRequest save(ChangeRequest request);

    Optional<ChangeRequest> findById(UUID id);

    List<ChangeRequest> findByStatus(ChangeRequestStatus status);
}
