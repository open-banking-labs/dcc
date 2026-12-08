package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/** POST /api/v1/entities and POST /api/v1/entities/validate payload. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record EntityRequest(String code, String conceptCode, String name, String description, String extendsCode,
                            String version, String baseVersion, List<FieldRequest> fields,
                            List<FieldRequest> addFields, List<String> removeFields) {
}
