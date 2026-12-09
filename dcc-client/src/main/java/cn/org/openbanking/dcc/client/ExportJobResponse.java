package cn.org.openbanking.dcc.client;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Async export job as returned by every job endpoint. */
public record ExportJobResponse(UUID exportId, String type, String format, String dialectCode, String templateCode,
                                String applicationCode, List<String> codes, boolean all, String status,
                                String fileName, String error, Instant createdAt, boolean baseline) {
}
