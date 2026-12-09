package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.shared.DataType;

/** Java-side type mapping. {@code format} is null for types without a Java-side format hint. */
public interface JavaTypeStrategy {

    String type(DataType type);

    String format(DataType type);
}
