package cn.org.openbanking.dcc.client;

import java.util.Map;

public record QualityRuleRequest(String code, String scope, String target, String type, String severity,
                                 Map<String, Object> params) {
}
