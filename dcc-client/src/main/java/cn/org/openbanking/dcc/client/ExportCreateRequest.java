package cn.org.openbanking.dcc.client;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

/** POST /api/v1/exports. Nullable fields select the tenant-wide default scope. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ExportCreateRequest(String type, String format, String templateCode, String applicationCode,
                                  List<String> codes, String dialect, Boolean baseline) {
}
