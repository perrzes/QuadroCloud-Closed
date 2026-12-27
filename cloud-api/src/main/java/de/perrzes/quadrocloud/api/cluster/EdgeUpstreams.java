package de.perrzes.quadrocloud.api.cluster;

import java.util.List;

public record EdgeUpstreams(List<String> java, List<String> bedrock) {
    public EdgeUpstreams {
        java = java == null ? List.of() : List.copyOf(java);
        bedrock = bedrock == null ? List.of() : List.copyOf(bedrock);
    }
}
