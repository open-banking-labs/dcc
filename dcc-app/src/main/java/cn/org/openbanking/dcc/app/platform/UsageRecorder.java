package cn.org.openbanking.dcc.app.platform;

import java.util.List;

/**
 * Records one metered call for the current tenant. Implementations accumulate into the current
 * month; callers record only after the write they are metering has succeeded.
 */
public interface UsageRecorder {

    String APPLY = "apply";
    String MAP = "map";
    String GENERATE = "generate";
    String EXPORT = "export";

    /** Fixed metric order exposed by the admin usage endpoint and used for invoice totals. */
    List<String> METRICS = List.of(APPLY, MAP, GENERATE, EXPORT);

    void record(String metric);

    /** No-op recorder for callers that do not meter (unit tests and read-only tools). */
    static UsageRecorder none() {
        return metric -> {
        };
    }
}
