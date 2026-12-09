package cn.org.openbanking.dcc.domain.governance;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface QualityRuleRepository {

    QualityRule save(QualityRule rule);

    Optional<QualityRule> findById(UUID id);

    List<QualityRule> findAll();

    List<QualityRule> findFor(String targetCode);

    boolean delete(UUID id);
}
