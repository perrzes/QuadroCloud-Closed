package de.perrzes.quadrocloud.node.prepare;

import de.perrzes.quadrocloud.api.cluster.ServiceAssignment;
import de.perrzes.quadrocloud.api.group.GroupDefinition;
import java.net.InetSocketAddress;
import java.nio.file.Path;

public record PreparationContext(
        ServiceAssignment assignment,
        Path directory,
        InetSocketAddress listen,
        Path jar,
        InetSocketAddress bedrockListen) {

    public GroupDefinition group() {
        return assignment.group();
    }

    public boolean crossplay() {
        return assignment.bedrock().enabled();
    }

    public String resolvePlaceholders(String value) {
        return value.replace("%service%", assignment.id())
                .replace("%group%", group().name())
                .replace("%port%", String.valueOf(listen.getPort()));
    }
}
