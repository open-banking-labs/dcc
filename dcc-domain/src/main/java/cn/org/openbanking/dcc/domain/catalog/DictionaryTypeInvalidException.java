package cn.org.openbanking.dcc.domain.catalog;

import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.DomainException;
import cn.org.openbanking.dcc.domain.shared.ErrorCode;

import java.util.Map;

/** dataType and its declared constraints do not match. */
public final class DictionaryTypeInvalidException extends DomainException {

    public DictionaryTypeInvalidException(String message, DataType dataType, String violation) {
        super(ErrorCode.DICTIONARY_TYPE_INVALID, message,
                Map.of("dataType", dataType == null ? "UNKNOWN" : dataType.name(), "violation", violation));
    }
}
