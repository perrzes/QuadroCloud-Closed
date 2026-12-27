package de.perrzes.quadrocloud.controller.console;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.ConsoleOutput;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;
import java.util.List;

final class StartCommand implements ConsoleCommand {
    private final ClusterController cluster;

    @Inject
    StartCommand(ClusterController cluster) {
        this.cluster = cluster;
    }

    @Override
    public String name() {
        return "start";
    }

    @Override
    public String usage() {
        return "start <group> [amount]";
    }

    @Override
    public String description() {
        return "Start services of a group";
    }

    @Override
    public void execute(List<String> arguments, ConsoleOutput output) {
        if (arguments.isEmpty() || arguments.size() > 2) {
            output.print("Usage: " + usage());
            return;
        }
        int amount = 0;
        if (arguments.size() == 2) {
            if (!arguments.get(1).matches("[1-9]\\d{0,2}")) {
                output.print("Amount must be a number between 1 and 999");
                return;
            }
            amount = Integer.parseInt(arguments.get(1));
        }
        output.print(cluster.start(arguments.get(0), amount));
    }

    @Override
    public List<String> complete(List<String> arguments) {
        return arguments.size() == 1 ? cluster.groupNames() : List.of();
    }
}
