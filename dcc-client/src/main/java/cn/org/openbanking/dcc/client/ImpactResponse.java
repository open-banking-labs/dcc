package cn.org.openbanking.dcc.client;

import java.util.List;

/** Impact result; total equals the number of impacts. */
public record ImpactResponse(int total, List<Impact> impacts) {

    public record Impact(String kind, String code, String field, String reason, String severity) {
    }
}
