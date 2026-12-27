package de.perrzes.quadrocloud.controller.console;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;

final class RestartCommand extends TargetCommand {
    @Inject
    RestartCommand(ClusterController cluster) {
        super(cluster);
    }

    @Override
    public String name() {
        return "restart";
    }

    @Override
    public String description() {
        return "Restart a service or a whole group";
    }

    @Override
    protected String apply(String target) {
        return cluster.restart(target);
    }
}
