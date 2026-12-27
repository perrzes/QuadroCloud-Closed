package de.perrzes.quadrocloud.api.cluster;

import java.util.List;
import java.util.Map;

public record NodeHeartbeat(
        String node,
        String address,
        int maxMemory,
        int processors,
        List<ServiceReport> services,
        Map<String, List<String>> logs) {
    public NodeHeartbeat {
        services = services == null ? List.of() : List.copyOf(services);
        logs = logs == null ? Map.of() : Map.copyOf(logs);
    }
}
