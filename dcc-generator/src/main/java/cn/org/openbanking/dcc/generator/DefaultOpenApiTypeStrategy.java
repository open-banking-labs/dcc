package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.shared.DataType;
import org.springframework.stereotype.Component;

/** The historical OpenAPI mapping, now an injectable default bean. */
@Component
public final class DefaultOpenApiTypeStrategy implements OpenApiTypeStrategy {

    @Override
    public String type(DataType type) {
        if (type == null) {
            return "string";
        }
        return switch (type) {
            case STRING, UUID, DATE, DATETIME, ENUM -> "string";
            case INTEGER, LONG -> "integer";
            case DECIMAL -> "number";
            case BOOLEAN -> "boolean";
            case JSON -> "object";
        };
    }

    @Override
    public String format(DataType type) {
        if (type == null) {
            return null;
        }
        return switch (type) {
            case UUID -> "uuid";
            case DATE -> "date";
            case DATETIME -> "date-time";
            case INTEGER -> "int32";
            case LONG -> "int64";
            default -> null;
        };
    }
}
