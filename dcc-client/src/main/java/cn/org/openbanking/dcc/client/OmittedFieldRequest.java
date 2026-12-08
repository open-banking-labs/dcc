package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

/** A required field deliberately omitted from a carrier. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record OmittedFieldRequest(String fieldCode, String reason) {
}
