package de.perrzes.quadrocloud.api.cluster;

import java.util.List;

public record BedrockSetup(
        boolean enabled, int publicPort, List<String> advertise, String identity) {
    public static final BedrockSetup DISABLED = new BedrockSetup(false, 0, List.of(), "");

    public BedrockSetup {
        advertise = advertise == null ? List.of() : List.copyOf(advertise);
        identity = identity == null ? "" : identity;
    }
}
