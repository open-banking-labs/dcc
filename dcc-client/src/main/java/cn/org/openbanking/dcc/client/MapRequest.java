package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/** POST /api/v1/materializations and MCP map request. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MapRequest(String entityCode, String entityVersion, String applicationCode, String targetKind,
                         String targetName, List<FieldMappingRequest> fieldMappings,
                         List<OmittedFieldRequest> omittedFields, String dialectCode,
                         PlacementRequest placement) {

    public MapRequest(String entityCode, String entityVersion, String applicationCode, String targetKind,
                      String targetName, List<FieldMappingRequest> fieldMappings,
                      List<OmittedFieldRequest> omittedFields) {
        this(entityCode, entityVersion, applicationCode, targetKind, targetName, fieldMappings, omittedFields,
                null, null);
    }

    public MapRequest(String entityCode, String entityVersion, String applicationCode, String targetKind,
                      String targetName, List<FieldMappingRequest> fieldMappings,
                      List<OmittedFieldRequest> omittedFields, PlacementRequest placement) {
        this(entityCode, entityVersion, applicationCode, targetKind, targetName, fieldMappings, omittedFields,
                null, placement);
    }
}
