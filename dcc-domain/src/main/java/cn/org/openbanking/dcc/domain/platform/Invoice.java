package cn.org.openbanking.dcc.domain.platform;

import java.util.List;
import java.util.UUID;

public record Invoice(UUID id, String tenantCode, String period, List<InvoiceLine> lines, long totalCents,
                      String status) {

    public static final String ISSUED = "ISSUED";
    public static final String PROCESSING = "PROCESSING";
    public static final String PAID = "PAID";
    public static final String FAILED = "FAILED";

    /** PAID is final; PROCESSING means another attempt currently owns the charge. */
    public boolean settledOrInFlight() {
        return PAID.equals(status) || PROCESSING.equals(status);
    }
}
