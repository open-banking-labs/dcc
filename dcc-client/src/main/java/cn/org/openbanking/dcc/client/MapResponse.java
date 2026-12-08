package cn.org.openbanking.dcc.client;

import java.util.List;

/** Map result; contentHash identifies the derived carrier. */
public record MapResponse(String materializationId, List<Artifact> artifacts) {

    public record Artifact(String kind, String ref, String contentHash) {
    }
}
