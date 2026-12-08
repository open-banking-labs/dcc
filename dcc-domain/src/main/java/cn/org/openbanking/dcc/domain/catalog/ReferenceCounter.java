package cn.org.openbanking.dcc.domain.catalog;

import cn.org.openbanking.dcc.domain.shared.Code;

import java.util.List;

/** Counts references and lists incoming references to a target; used by reuse search and impact. */
public interface ReferenceCounter {

    int countFrom(ReferenceKind kind, Code code);

    /** Incoming references to one target code in the current tenant. */
    default List<Reference> to(Code code) {
        return List.of();
    }
}
