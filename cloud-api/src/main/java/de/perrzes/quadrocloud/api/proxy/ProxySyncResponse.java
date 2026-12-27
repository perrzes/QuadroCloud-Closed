package de.perrzes.quadrocloud.api.proxy;

import java.util.List;

public record ProxySyncResponse(
        List<BackendServer> servers, boolean maintenance, ResourcePack pack) {
    public ProxySyncResponse {
        servers = servers == null ? List.of() : List.copyOf(servers);
    }
}
