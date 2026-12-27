package de.perrzes.quadrocloud.controller.console;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.ConsoleOutput;
import de.perrzes.quadrocloud.common.console.ConsoleScreen;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;
import java.util.List;
import java.util.Optional;

final class ScreenCommand implements ConsoleCommand {
    private final ClusterController cluster;

    @Inject
    ScreenCommand(ClusterController cluster) {
        this.cluster = cluster;
    }

    @Override
    public String name() {
        return "screen";
    }

    @Override
    public String usage() {
        return "screen <service>";
    }

    @Override
    public String description() {
        return "Follow the console of a service";
    }

    @Override
    public void execute(List<String> arguments, ConsoleOutput output) {
        if (arguments.size() != 1) {
            output.print("Usage: " + usage());
            return;
        }
        String service = arguments.get(0);
        Optional<Runnable> detach = cluster.watch(service, output::print);
        if (detach.isEmpty()) {
            output.print("Unknown service: " + service);
            return;
        }
        output.print("Attached to " + service + ", an empty line detaches");
        output.attach(
                new ConsoleScreen() {
                    @Override
                    public void input(String line) {
                        if (!cluster.execute(service, line)) {
                            output.print(service + " is not running");
                        }
                    }

                    @Override
                    public void close() {
                        detach.get().run();
                        output.print("Detached from " + service);
                    }
                });
    }

    @Override
    public List<String> complete(List<String> arguments) {
        return arguments.size() == 1 ? cluster.serviceIds() : List.of();
    }
}
