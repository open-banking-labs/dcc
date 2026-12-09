package cn.org.openbanking.dcc.app.materialize;

import cn.org.openbanking.dcc.domain.materialize.Materialization;
import cn.org.openbanking.dcc.domain.materialize.MaterializationHash;

/** Injectable fingerprinting port; the default is the pure domain algorithm. */
public interface MaterializationHasher {

    MaterializationHash.Fingerprint of(Materialization materialization);

    MaterializationHasher DEFAULT = MaterializationHash::of;
}
