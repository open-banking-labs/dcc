package cn.org.openbanking.dcc.client;

import java.util.List;

/** Table/column drift report for a real target database. */
public record DatabaseDriftResponse(List<Finding> findings) {

    public record Finding(String kind, String ref, String column, String severity, String message) {
    }
}
