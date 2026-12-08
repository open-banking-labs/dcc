package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

/** One field-to-carrier mapping. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FieldMappingRequest(String fieldCode, String targetField, Integer length, Integer precision,
                                  Integer scale, String masking, Boolean nullable) {
}
