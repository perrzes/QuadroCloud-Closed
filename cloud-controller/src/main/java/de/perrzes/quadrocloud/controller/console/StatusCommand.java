package de.perrzes.quadrocloud.controller.console;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.api.service.ServiceState;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.ConsoleOutput;
import de.perrzes.quadrocloud.common.console.Theme;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;
import de.perrzes.quadrocloud.controller.cluster.NodeStatus;
import de.perrzes.quadrocloud.controller.cluster.ServiceStatus;
import java.net.InetSocketAddress;
import java.util.List;

final class StatusCommand implements ConsoleCommand {
    private final ClusterController cluster;
    private final Theme theme;

    @Inject
    StatusCommand(ClusterController cluster, Theme theme) {
        this.theme = theme;
        this.cluster = cluster;
    }

    @Override
    public String name() {
        return "status";
    }

    @Override
    public String usage() {
        return "status";
    }

    @Override
    public String description() {
        return "Show nodes and services";
    }

    @Override
    public void execute(List<String> arguments, ConsoleOutput output) {
        output.print("");
        output.print(
                theme.bold(
                        String.format(
                                "  %-16s %-16s %-18s %5s %8s",
                                "NODE", "ADDRESS", "MEMORY (MB)", "CPUS", "SERVICES")));
        for (NodeStatus node : cluster.nodeStatus()) {
            output.print(
                    String.format(
                            "  %-16s %-16s %-18s %5d %8d",
                            node.name(),
                            node.address(),
                            node.usedMemory() + " / " + node.maxMemory(),
                            node.processors(),
                            node.services()));
        }
        output.print("");
        output.print(
                theme.bold(
                        String.format(
                                "  %-20s %-12s %-12s %-22s %9s %5s %8s",
                                "SERVICE", "STATE", "NODE", "ADDRESS", "PLAYERS", "CPU",
                                "MEMORY")));
        for (ServiceStatus service : cluster.serviceStatus()) {
            String address =
                    service.port() == 0
                            ? "-"
                            : NetworkAddresses.format(
                                    new InetSocketAddress(service.host(), service.port()));
            output.print(
                    String.format(
                            "  %-20s %s %-12s %-22s %9s %4d%% %8d",
                            service.id(),
                            colored(service.state()),
                            service.node(),
                            address,
                            service.players() + "/" + service.maxPlayers(),
                            service.cpuPercent(),
                            service.memory()));
        }
        output.print("");
    }

    private String colored(ServiceState state) {
        String text = String.format("%-12s", "● " + state);
        return switch (state) {
            case RUNNING -> theme.success(text);
            case CRASHED -> theme.error(text);
            case STOPPED -> theme.muted(text);
            default -> theme.warning(text);
        };
    }
}
