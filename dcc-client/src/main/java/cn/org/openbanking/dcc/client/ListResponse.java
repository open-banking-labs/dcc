package cn.org.openbanking.dcc.client;

import java.util.List;
import java.util.UUID;

/**
 * Wire shape for the console list endpoints. {@code results} mirrors {@code items} so the same
 * response can be consumed like the search response; both carry the same ordered rows.
 */
public record ListResponse<T>(List<T> items, List<T> results) {

    public ListResponse(List<T> rows) {
        this(rows, rows);
    }

    public record Entry(String kind, String code, String name, String status, String version,
                        String summary, int usageCount) {
    }

    public record Version(String code, String version, String name, String status, String description) {
    }

    public record Materialization(UUID id, String entityCode, String entityVersion, String applicationCode,
                                  String targetKind, String targetName, PlacementRequest placement) {

        public Materialization(UUID id, String entityCode, String entityVersion, String applicationCode,
                               String targetKind, String targetName) {
            this(id, entityCode, entityVersion, applicationCode, targetKind, targetName, null);
        }
    }
}
