package cn.org.openbanking.dcc.domain.platform;

import java.util.List;
import java.util.UUID;

public record Invoice(UUID id, String tenantCode, String period, List<InvoiceLine> lines, long totalCents,
                      String status) {
}
