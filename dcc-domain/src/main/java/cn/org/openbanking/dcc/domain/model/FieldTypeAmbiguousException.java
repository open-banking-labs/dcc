package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

import java.util.Map;

/** Field type source is ambiguous; see FIELD_TYPE_AMBIGUOUS. */
public final class FieldTypeAmbiguousException extends DomainException {

    public FieldTypeAmbiguousException(String message, String path) {
        super(ErrorCode.FIELD_TYPE_AMBIGUOUS, message, Map.of("path", path));
    }
}
