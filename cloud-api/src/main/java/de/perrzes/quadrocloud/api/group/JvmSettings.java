package de.perrzes.quadrocloud.api.group;

import java.util.List;

public record JvmSettings(
        JvmProfile profile, List<String> extraArguments, String javaPath, int javaVersion) {
    public JvmSettings {
        extraArguments = extraArguments == null ? List.of() : List.copyOf(extraArguments);
    }
}
