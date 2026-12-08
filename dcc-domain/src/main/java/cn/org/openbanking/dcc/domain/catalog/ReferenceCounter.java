package cn.org.openbanking.dcc.domain.catalog;

import cn.org.openbanking.dcc.domain.shared.Code;

/** Counts references coming from {@code sourceKind} to {@code targetCode}; used by reuse search. */
public interface ReferenceCounter {

    int countFrom(ReferenceKind kind, Code code);
}
