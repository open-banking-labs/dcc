package cn.org.openbanking.dcc.generator;

import cn.org.openbanking.dcc.domain.catalog.EnumValue;
import cn.org.openbanking.dcc.domain.shared.DataType;

import java.util.List;

/** L2 field joined with its L3 projection, resolved dictionary constraints and target types. */
public record ArtifactField(String fieldCode, String targetField, DataType dataType, Integer length,
                            Integer precision, Integer scale, boolean required, boolean nullable,
                            boolean identity, String pattern, List<EnumValue> enumValues, String sqlType,
                            String javaType, String openApiType, String openApiFormat) {

    public ArtifactField {
        enumValues = enumValues == null ? List.of() : List.copyOf(enumValues);
    }

    /** DTO template view: the Java field name. */
    public String name() {
        return javaName();
    }

    /** DTO template view: the mapped Java type. */
    public String type() {
        return javaType;
    }

    public String javaName() {
        return Names.javaIdentifier(targetField);
    }

    public Integer maxLength() {
        return length;
    }

    public String javaPattern() {
        return Names.javaString(pattern);
    }
}
