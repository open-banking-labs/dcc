package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.shared.DataType;
import org.springframework.stereotype.Component;

/** The historical Java mapping, now an injectable default bean. */
@Component
public final class DefaultJavaTypeStrategy implements JavaTypeStrategy {

    @Override
    public String type(DataType type) {
        if (type == null) {
            return "String";
        }
        return switch (type) {
            case STRING, ENUM -> "String";
            case INTEGER -> "Integer";
            case LONG -> "Long";
            case DECIMAL -> "java.math.BigDecimal";
            case BOOLEAN -> "Boolean";
            case DATE -> "java.time.LocalDate";
            case DATETIME -> "java.time.Instant";
            case UUID -> "java.util.UUID";
            case JSON -> "java.util.Map<String, Object>";
        };
    }

    @Override
    public String format(DataType type) {
        return null;
    }
}
