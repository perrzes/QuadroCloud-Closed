package de.perrzes.quadrocloud.controller.console;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;

final class StopCommand extends TargetCommand {
    @Inject
    StopCommand(ClusterController cluster) {
        super(cluster);
    }

    @Override
    public String name() {
        return "stop";
    }

    @Override
    public String description() {
        return "Stop a service or a whole group";
    }

    @Override
    protected String apply(String target) {
        return cluster.stop(target);
    }
}
