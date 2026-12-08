package cn.org.openbanking.dcc.client;

import java.util.List;

/** Search result; fields mirror contracts/mcp-tools.md. */
public record SearchResponse(List<SearchHit> results) {

    public record SearchHit(String kind, String code, String name, String summary, String status,
                            int usageCount, double score) {
    }
}
