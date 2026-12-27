package de.perrzes.quadrocloud.controller.console;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.ConsoleOutput;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;
import java.util.List;

final class ExecuteCommand implements ConsoleCommand {
    private final ClusterController cluster;

    @Inject
    ExecuteCommand(ClusterController cluster) {
        this.cluster = cluster;
    }

    @Override
    public String name() {
        return "cmd";
    }

    @Override
    public String usage() {
        return "cmd <service> <command>";
    }

    @Override
    public String description() {
        return "Run a command on a service";
    }

    @Override
    public void execute(List<String> arguments, ConsoleOutput output) {
        if (arguments.size() < 2) {
            output.print("Usage: " + usage());
            return;
        }
        String line = String.join(" ", arguments.subList(1, arguments.size()));
        output.print(
                cluster.execute(arguments.get(0), line)
                        ? "Sent to " + arguments.get(0)
                        : arguments.get(0) + " is not running");
    }

    @Override
    public List<String> complete(List<String> arguments) {
        return arguments.size() == 1 ? cluster.serviceIds() : List.of();
    }
}
