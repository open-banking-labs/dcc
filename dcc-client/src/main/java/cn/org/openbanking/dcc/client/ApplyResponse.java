package cn.org.openbanking.dcc.client;

/** Apply result; BREAKING changes carry a changeRequestId and no new version. */
public record ApplyResponse(String code, String version, String status, String changeKind,
                            String changeRequestId) {
}
