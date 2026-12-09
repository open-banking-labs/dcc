package cn.org.openbanking.dcc.app.materialize;

import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationHash;
import org.springframework.stereotype.Component;

/** Spring bean that exposes the domain fingerprint algorithm to the use cases. */
@Component
public final class DomainMaterializationHasher implements MaterializationHasher {

    @Override
    public MaterializationHash.Fingerprint of(Materialization materialization) {
        return MaterializationHash.of(materialization);
    }
}
