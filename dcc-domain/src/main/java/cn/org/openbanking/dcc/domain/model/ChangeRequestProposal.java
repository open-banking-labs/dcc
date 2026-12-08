package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.SemVer;

import java.util.Map;

/** Pending approval proposal generated for a breaking change. */
public record ChangeRequestProposal(Code targetCode, SemVer fromVersion, ChangeKind changeKind,
                                    Map<String, Object> diff, String status) {

    public ChangeRequestProposal {
        diff = Map.copyOf(diff);
    }
}
