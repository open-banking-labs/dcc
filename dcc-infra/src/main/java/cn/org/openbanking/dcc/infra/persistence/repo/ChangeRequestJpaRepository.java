package cn.org.openbanking.dcc.infra.persistence.repo;

import cn.org.openbanking.dcc.infra.persistence.entity.ChangeRequestEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ChangeRequestJpaRepository extends JpaRepository<ChangeRequestEntity, UUID> {
}
