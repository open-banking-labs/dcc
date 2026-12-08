package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.shared.DataType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** T-02 · DataType to SQL / Java / OpenAPI mapping, including S-06 precision and scale. */
class TypeMappingTest {

    @Test
    void s06_decimalUsesPrecisionAndScale() {
        assertThat(TypeMapping.sql(DataType.DECIMAL, null, 18, 2)).isEqualTo("numeric(18,2)");
        assertThat(TypeMapping.sql(DataType.DECIMAL, null, 18, null)).isEqualTo("numeric(18)");
        assertThat(TypeMapping.sql(DataType.DECIMAL, null, null, null)).isEqualTo("numeric");
    }

    @Test
    void s01_stringUsesLength() {
        assertThat(TypeMapping.sql(DataType.STRING, 32, null, null)).isEqualTo("varchar(32)");
        assertThat(TypeMapping.sql(DataType.STRING, null, null, null)).isEqualTo("varchar");
        assertThat(TypeMapping.sql(DataType.UUID, null, null, null)).isEqualTo("uuid");
        assertThat(TypeMapping.sql(DataType.JSON, null, null, null)).isEqualTo("jsonb");
        assertThat(TypeMapping.sql(DataType.DATETIME, null, null, null)).isEqualTo("timestamp");
    }

    @Test
    void s04_javaTypesAreSelfContained() {
        assertThat(TypeMapping.java(DataType.STRING)).isEqualTo("String");
        assertThat(TypeMapping.java(DataType.INTEGER)).isEqualTo("Integer");
        assertThat(TypeMapping.java(DataType.LONG)).isEqualTo("Long");
        assertThat(TypeMapping.java(DataType.DECIMAL)).isEqualTo("java.math.BigDecimal");
        assertThat(TypeMapping.java(DataType.BOOLEAN)).isEqualTo("Boolean");
        assertThat(TypeMapping.java(DataType.DATE)).isEqualTo("java.time.LocalDate");
        assertThat(TypeMapping.java(DataType.DATETIME)).isEqualTo("java.time.Instant");
        assertThat(TypeMapping.java(DataType.UUID)).isEqualTo("java.util.UUID");
        assertThat(TypeMapping.java(DataType.ENUM)).isEqualTo("String");
        assertThat(TypeMapping.java(DataType.JSON)).isEqualTo("java.util.Map<String, Object>");
    }

    @Test
    void s03_openApiTypesAndFormats() {
        assertThat(TypeMapping.openApi(DataType.STRING)).isEqualTo("string");
        assertThat(TypeMapping.openApi(DataType.INTEGER)).isEqualTo("integer");
        assertThat(TypeMapping.openApi(DataType.LONG)).isEqualTo("integer");
        assertThat(TypeMapping.openApi(DataType.DECIMAL)).isEqualTo("number");
        assertThat(TypeMapping.openApi(DataType.BOOLEAN)).isEqualTo("boolean");
        assertThat(TypeMapping.openApi(DataType.JSON)).isEqualTo("object");
        assertThat(TypeMapping.openApiFormat(DataType.UUID)).isEqualTo("uuid");
        assertThat(TypeMapping.openApiFormat(DataType.DATE)).isEqualTo("date");
        assertThat(TypeMapping.openApiFormat(DataType.DATETIME)).isEqualTo("date-time");
        assertThat(TypeMapping.openApiFormat(DataType.STRING)).isNull();
    }
}
