package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.shared.DataType;

/** Logical DataType to PostgreSQL SQL, Java and OpenAPI 3.1 scalar mappings. */
public final class TypeMapping {

    private TypeMapping() {
    }

    /** SQL type including STRING length and DECIMAL precision/scale. */
    public static String sql(DataType type, Integer length, Integer precision, Integer scale) {
        if (type == null) {
            return "varchar";
        }
        return switch (type) {
            case STRING, ENUM -> length == null ? "varchar" : "varchar(" + length + ")";
            case INTEGER -> "integer";
            case LONG -> "bigint";
            case DECIMAL -> precision == null ? "numeric"
                    : scale == null ? "numeric(" + precision + ")" : "numeric(" + precision + "," + scale + ")";
            case BOOLEAN -> "boolean";
            case DATE -> "date";
            case DATETIME -> "timestamp";
            case UUID -> "uuid";
            case JSON -> "jsonb";
        };
    }

    public static String sql(DataType type) {
        return sql(type, null, null, null);
    }

    /** Alias matching the historical generator's strategy API. */
    public static String sqlType(DataType type, Integer length, Integer precision, Integer scale) {
        return sql(type, length, precision, scale);
    }

    /** Java type; non-java.lang types are fully qualified so the record needs no imports. */
    public static String java(DataType type) {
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

    public static String javaType(DataType type) {
        return java(type);
    }

    /** OpenAPI 3.1 JSON Schema primitive type. */
    public static String openApi(DataType type) {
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

    public static String openApiType(DataType type) {
        return openApi(type);
    }

    /** Optional JSON Schema format; null when the type has no standard format. */
    public static String openApiFormat(DataType type) {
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
