package de.perrzes.quadrocloud.api.cluster;

import java.util.List;

public record NodeInstructions(
        List<ServiceAssignment> services,
        List<ConsoleInput> commands,
        List<String> watchedServices) {
    public NodeInstructions {
        services = services == null ? List.of() : List.copyOf(services);
        commands = commands == null ? List.of() : List.copyOf(commands);
        watchedServices = watchedServices == null ? List.of() : List.copyOf(watchedServices);
    }
}
