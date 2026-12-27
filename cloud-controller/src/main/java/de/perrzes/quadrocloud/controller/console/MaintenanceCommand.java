package de.perrzes.quadrocloud.controller.console;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.ConsoleOutput;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;
import java.util.List;

final class MaintenanceCommand implements ConsoleCommand {
    private final ClusterController cluster;

    @Inject
    MaintenanceCommand(ClusterController cluster) {
        this.cluster = cluster;
    }

    @Override
    public String name() {
        return "maintenance";
    }

    @Override
    public String usage() {
        return "maintenance [on|off]";
    }

    @Override
    public String description() {
        return "Only admit players with quadrocloud.maintenance";
    }

    @Override
    public void execute(List<String> arguments, ConsoleOutput output) {
        if (arguments.equals(List.of("on")) || arguments.equals(List.of("off"))) {
            cluster.maintenance(arguments.get(0).equals("on"));
        }
        output.print("Maintenance is " + (cluster.maintenance() ? "on" : "off"));
    }
}
