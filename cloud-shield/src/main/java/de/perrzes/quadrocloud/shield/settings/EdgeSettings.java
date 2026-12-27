package de.perrzes.quadrocloud.shield.settings;

import java.util.List;

public record EdgeSettings(
        EdgeMode mode,
        String bind,
        String publicAddress,
        String motd,
        int maxPlayers,
        boolean acceptTransfers,
        int handshakeTimeoutMillis,
        int idleTimeoutSeconds,
        List<String> trustedProxies,
        List<String> upstreams,
        List<String> hostnames,
        BedrockSettings bedrock) {

    public EdgeSettings {
        publicAddress = publicAddress == null ? "" : publicAddress.strip();
        trustedProxies = trustedProxies == null ? List.of() : List.copyOf(trustedProxies);
        upstreams = upstreams == null ? List.of() : List.copyOf(upstreams);
        hostnames = hostnames == null ? List.of() : List.copyOf(hostnames);
        bedrock = bedrock == null ? BedrockSettings.defaults() : bedrock;
    }

    public static EdgeSettings defaults() {
        return new EdgeSettings(
                EdgeMode.EMBEDDED,
                "0.0.0.0:25565",
                "",
                "",
                0,
                false,
                5000,
                45,
                List.of(),
                List.of(),
                List.of(),
                BedrockSettings.defaults());
    }
}
