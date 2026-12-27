package de.perrzes.quadrocloud.controller.console;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.api.group.GroupDefinition;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.ConsoleOutput;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;
import de.perrzes.quadrocloud.controller.cluster.GroupStatus;
import java.util.List;
import java.util.Locale;

final class GroupsCommand implements ConsoleCommand {
    private final ClusterController cluster;

    @Inject
    GroupsCommand(ClusterController cluster) {
        this.cluster = cluster;
    }

    @Override
    public String name() {
        return "groups";
    }

    @Override
    public String usage() {
        return "groups";
    }

    @Override
    public String description() {
        return "Show the configured groups";
    }

    @Override
    public void execute(List<String> arguments, ConsoleOutput output) {
        for (GroupStatus status : cluster.groupStatus()) {
            GroupDefinition group = status.definition();
            output.print(
                    String.format(
                            "%-16s %-9s %-10s %6d MB  %d/%d..%d%s",
                            group.name(),
                            group.software().name().toLowerCase(Locale.ROOT),
                            group.version(),
                            group.memory(),
                            status.active(),
                            group.scaling().min(),
                            group.scaling().max(),
                            status.stopped()
                                    ? "  stopped"
                                    : status.paused() ? "  paused after crashes" : ""));
        }
    }
}
