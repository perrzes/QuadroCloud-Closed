package de.perrzes.quadrocloud.api.group;

import de.perrzes.quadrocloud.api.software.SoftwareType;
import java.util.List;
import java.util.Map;

public record GroupDefinition(
        String name,
        SoftwareType software,
        String version,
        String build,
        String minClientVersion,
        int memory,
        boolean persistent,
        String node,
        boolean lobby,
        int priority,
        int maxPlayers,
        List<String> templates,
        ScalingSettings scaling,
        JvmSettings jvm,
        ProxySettings proxy,
        FoliaSettings folia,
        String jar,
        Map<String, String> properties) {

    public GroupDefinition {
        minClientVersion = minClientVersion == null ? "" : minClientVersion.strip();
        templates = templates == null ? List.of() : List.copyOf(templates);
        properties = properties == null ? Map.of() : Map.copyOf(properties);
    }

    public static GroupDefinition defaults(String name, SoftwareType software) {
        boolean isProxy = software.isProxy();
        return new GroupDefinition(
                name,
                software,
                "latest",
                "",
                "",
                isProxy ? 512 : 2048,
                false,
                "",
                false,
                isProxy ? 0 : 10,
                isProxy ? 500 : 100,
                List.of(),
                new ScalingSettings(1, 1, 0, 75, 300),
                new JvmSettings(JvmProfile.RECOMMENDED, List.of(), "", 25),
                new ProxySettings(true, "A QuadroCloud server", 0, true, false),
                new FoliaSettings(0),
                "server.jar",
                Map.of());
    }

    public boolean isProxy() {
        return software.isProxy();
    }
}
