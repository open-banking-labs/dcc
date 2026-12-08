package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

/** A logical entity field as accepted by validate/apply payloads. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record FieldRequest(String code, String name, String dictionaryCode, String inlineType, Boolean required,
                           Boolean identity, Integer length, Integer precision, Integer scale, String sensitivity,
                           String derivedExpression, String description) {
}
