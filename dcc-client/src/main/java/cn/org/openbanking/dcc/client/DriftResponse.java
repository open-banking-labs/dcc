package cn.org.openbanking.dcc.client;

import java.util.List;

/** Read-only drift report; findings is empty when the application has no drift. */
public record DriftResponse(List<Finding> findings) {

    public record Finding(String kind, String ref, String severity, String expected, String actual) {
    }
}
