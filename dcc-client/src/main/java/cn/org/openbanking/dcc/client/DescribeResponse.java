package cn.org.openbanking.dcc.client;

import java.util.List;

/** Describe result; referenced dictionaries are inlined, not returned as bare codes. */
public record DescribeResponse(String kind, String code, String name, String status, String version,
                               String description, List<String> aliases, String domainCode, String owner,
                               String sensitivity, List<FieldView> fields, List<DictionaryRef> references) {

    /** Keeps the pre-governance-fields constructor usable for callers that only map kind/code/name. */
    public DescribeResponse(String kind, String code, String name, String status, String version,
                            String description, List<String> aliases, List<FieldView> fields,
                            List<DictionaryRef> references) {
        this(kind, code, name, status, version, description, aliases, null, null, null, fields, references);
    }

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
