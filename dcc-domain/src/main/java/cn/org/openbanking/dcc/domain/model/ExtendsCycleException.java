package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

import java.util.Map;

/** The extends chain contains a cycle. */
public final class ExtendsCycleException extends DomainException {

    public ExtendsCycleException(String message) {
        super(ErrorCode.EXTENDS_CYCLE, message, Map.of("violation", "extends"));
    }
}
