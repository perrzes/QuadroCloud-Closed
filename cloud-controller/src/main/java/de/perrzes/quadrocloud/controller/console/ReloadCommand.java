package de.perrzes.quadrocloud.controller.console;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.ConsoleOutput;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;
import java.io.IOException;
import java.util.List;

final class ReloadCommand implements ConsoleCommand {
    private final ClusterController cluster;

    @Inject
    ReloadCommand(ClusterController cluster) {
        this.cluster = cluster;
    }

    @Override
    public String name() {
        return "reload";
    }

    @Override
    public String usage() {
        return "reload";
    }

    @Override
    public String description() {
        return "Reload the group files";
    }

    @Override
    public void execute(List<String> arguments, ConsoleOutput output) {
        try {
            cluster.reload();
            output.print("Groups reloaded, running services keep their settings until restarted");
        } catch (IOException e) {
            output.print("Reload failed: " + e.getMessage());
        }
    }
}
