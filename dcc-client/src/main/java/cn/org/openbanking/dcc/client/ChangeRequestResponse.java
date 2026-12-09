package cn.org.openbanking.dcc.client;

import java.util.UUID;

public record ChangeRequestResponse(UUID id, String target, String targetType, String changeKind, String status,
                                    String diffSummary, String requestedBy, String decidedBy) {
}
