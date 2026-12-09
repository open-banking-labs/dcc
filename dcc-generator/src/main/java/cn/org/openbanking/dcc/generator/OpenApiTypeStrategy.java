package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.shared.DataType;

/** OpenAPI 3.1 scalar type and optional JSON Schema format. */
public interface OpenApiTypeStrategy {

    String type(DataType type);

    String format(DataType type);
}
