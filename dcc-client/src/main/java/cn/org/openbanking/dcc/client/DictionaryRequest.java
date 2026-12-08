package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/** POST /api/v1/dictionaries payload. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DictionaryRequest(String code, String name, String dataType, Integer length, Integer precision,
                                Integer scale, Boolean required, String pattern, List<EnumValueRequest> enumValues,
                                String sensitivity) {

    public record EnumValueRequest(String code, String label) {
    }
}
