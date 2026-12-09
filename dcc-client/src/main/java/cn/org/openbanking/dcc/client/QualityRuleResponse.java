package cn.org.openbanking.dcc.client;

import java.util.UUID;

public record QualityRuleResponse(UUID id, String code, String scope, String target, String type, String severity,
                                  String expression) {
}
