package de.perrzes.quadrocloud.api.proxy;

import java.util.Map;

public record ProxySyncRequest(String service, int players, Map<String, Integer> servers) {
    public ProxySyncRequest {
        servers = servers == null ? Map.of() : Map.copyOf(servers);
    }
}
