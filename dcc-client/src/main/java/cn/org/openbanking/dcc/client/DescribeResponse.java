package cn.org.openbanking.dcc.client;

import java.util.List;

/** Describe result; referenced dictionaries are inlined, not returned as bare codes. */
public record DescribeResponse(String kind, String code, String name, String status, String version,
                               String description, List<String> aliases, List<FieldView> fields,
                               List<DictionaryRef> references) {

    public record FieldView(String code, String name, String dictionaryCode, String dataType, boolean required,
                            Integer length, Integer precision, Integer scale, String sensitivity, boolean identity,
                            String derivedExpression, DictionaryRef dictionary) {
    }

    public record DictionaryRef(String code, String dataType, boolean required, Integer length, Integer precision,
                                Integer scale, String pattern, List<EnumValue> enumValues, String sensitivity,
                                String status) {
    }

    public record EnumValue(String code, String label) {
    }
}
