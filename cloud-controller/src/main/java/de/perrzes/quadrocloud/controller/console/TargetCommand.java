package de.perrzes.quadrocloud.controller.console;

import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.ConsoleOutput;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;
import java.util.List;
import java.util.stream.Stream;

abstract class TargetCommand implements ConsoleCommand {
    protected final ClusterController cluster;

    TargetCommand(ClusterController cluster) {
        this.cluster = cluster;
    }

    protected abstract String apply(String target);

    @Override
    public String usage() {
        return name() + " <group|service>";
    }

    @Override
    public void execute(List<String> arguments, ConsoleOutput output) {
        if (arguments.size() != 1) {
            output.print("Usage: " + usage());
            return;
        }
        output.print(apply(arguments.get(0)));
    }

    @Override
    public List<String> complete(List<String> arguments) {
        return arguments.size() == 1
                ? Stream.concat(cluster.groupNames().stream(), cluster.serviceIds().stream())
                        .toList()
                : List.of();
    }
}
