package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/** POST /api/v1/concepts payload. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ConceptRequest(String code, String name, String definition, List<String> aliases,
                             String domainCode, String owner, String sensitivity) {
}
