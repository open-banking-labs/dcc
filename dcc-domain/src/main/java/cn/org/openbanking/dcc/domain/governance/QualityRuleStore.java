package cn.org.openbanking.dcc.domain.governance;

import cn.org.openbanking.dcc.domain.shared.Code;

import java.util.List;
import java.util.Optional;

/** Persistence port for tenant-scoped L5 quality rules. */
public interface QualityRuleStore {

    QualityRule save(QualityRule rule);

    Optional<QualityRule> findByCode(Code code);

    List<QualityRule> findAll();

    boolean deleteByCode(Code code);
}
