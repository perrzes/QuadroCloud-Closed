package de.perrzes.quadrocloud.node;

import java.util.List;

public record NodeSettings(
        String name, String address, String proxyAddress, int maxMemory, List<String> relays) {
    public NodeSettings {
        relays = relays == null ? List.of() : List.copyOf(relays);
    }

    public String proxyBindAddress() {
        return proxyAddress == null || proxyAddress.isBlank() ? address : proxyAddress;
    }
}
