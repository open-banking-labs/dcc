package cn.org.openbanking.dcc.domain.model;

import cn.org.openbanking.dcc.domain.shared.Code;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.domain.shared.LifecycleStatus;
import cn.org.openbanking.dcc.domain.shared.Sensitivity;

/** Minimal upstream view a LogicalField checks its constraints against. */
public record DictionaryConstraint(Code code, DataType dataType, boolean required, Integer length,
                                   Integer precision, Integer scale, Sensitivity sensitivity,
                                   LifecycleStatus status) {
}
