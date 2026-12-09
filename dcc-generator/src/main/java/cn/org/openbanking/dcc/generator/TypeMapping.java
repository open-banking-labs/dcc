package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.export.SqlDialect;
import cn.org.openbanking.dcc.domain.shared.DataType;
import cn.org.openbanking.dcc.generator.dialect.PostgreSqlDialect;

/** Logical DataType to SQL, Java and OpenAPI 3.1 scalar mappings. */
public final class TypeMapping {

    /** Historical SQL output; dialect-aware callers use SqlDialect.columnType directly. */
    private static final SqlDialect DEFAULT_SQL_DIALECT = new PostgreSqlDialect();
    private static final JavaTypeStrategy DEFAULT_JAVA_TYPES = new DefaultJavaTypeStrategy();
    private static final OpenApiTypeStrategy DEFAULT_OPEN_API_TYPES = new DefaultOpenApiTypeStrategy();

    private TypeMapping() {
    }

    /** SQL type including STRING length and DECIMAL precision/scale. */
    public static String sql(DataType type, Integer length, Integer precision, Integer scale) {
        return DEFAULT_SQL_DIALECT.columnType(type, length, precision, scale);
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
        return DEFAULT_JAVA_TYPES.type(type);
    }

    public static String javaType(DataType type) {
        return java(type);
    }

    /** OpenAPI 3.1 JSON Schema primitive type. */
    public static String openApi(DataType type) {
        return DEFAULT_OPEN_API_TYPES.type(type);
    }

    public static String openApiType(DataType type) {
        return openApi(type);
    }

    /** Optional JSON Schema format; null when the type has no standard format. */
    public static String openApiFormat(DataType type) {
        return DEFAULT_OPEN_API_TYPES.format(type);
    }
}
