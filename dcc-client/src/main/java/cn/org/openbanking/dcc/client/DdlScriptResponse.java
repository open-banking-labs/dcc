package cn.org.openbanking.dcc.client;

import java.time.Instant;

/** REST view of one stored DDL migration script. */
public record DdlScriptResponse(String scriptVersion, String description, String applicationCode, String targetRef,
                                String entityCode, String fromVersion, String toVersion, String dialectCode,
                                String script, String checksum, boolean requiresReview, Instant createdAt) {
}
