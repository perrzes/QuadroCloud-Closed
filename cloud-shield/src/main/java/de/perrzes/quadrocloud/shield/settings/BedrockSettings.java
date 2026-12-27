package de.perrzes.quadrocloud.shield.settings;

import java.util.List;

public record BedrockSettings(
        boolean enabled, String bind, List<String> upstreams, int maxSessionsPerIp) {
    public BedrockSettings {
        upstreams = upstreams == null ? List.of() : List.copyOf(upstreams);
    }

    public static BedrockSettings defaults() {
        return new BedrockSettings(true, "0.0.0.0:19132", List.of(), 8);
    }
}
