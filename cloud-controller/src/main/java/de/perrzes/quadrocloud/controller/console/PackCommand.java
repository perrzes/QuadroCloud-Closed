package de.perrzes.quadrocloud.controller.console;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.ConsoleOutput;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;
import de.perrzes.quadrocloud.controller.pack.ResourcePacks;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

final class PackCommand implements ConsoleCommand {
    private final ResourcePacks packs;
    private final ClusterController cluster;

    @Inject
    PackCommand(ResourcePacks packs, ClusterController cluster) {
        this.packs = packs;
        this.cluster = cluster;
    }

    @Override
    public String name() {
        return "pack";
    }

    @Override
    public String usage() {
        return "pack [pull <service>|require on|off|remove]";
    }

    @Override
    public String description() {
        return "Network resource pack for Java players";
    }

    @Override
    public void execute(List<String> arguments, ConsoleOutput output) {
        String action = arguments.isEmpty() ? "status" : arguments.get(0);
        try {
            switch (action) {
                case "status" -> status(output);
                case "pull" -> {
                    if (arguments.size() != 2 || !arguments.get(1).matches("[A-Za-z0-9_-]{1,40}")) {
                        output.print("Usage: pack pull <service>");
                        return;
                    }
                    Path copied = packs.pull(arguments.get(1));
                    output.print("Using " + copied.getFileName() + " from " + arguments.get(1));
                    status(output);
                }
                case "require" -> {
                    packs.required(arguments.size() > 1 && arguments.get(1).equals("on"));
                    status(output);
                }
                case "remove" -> {
                    packs.remove();
                    output.print("Removed the network resource pack");
                }
                default -> output.print("Usage: " + usage());
            }
        } catch (IOException e) {
            output.print(e.getMessage());
        }
    }

    @Override
    public List<String> complete(List<String> arguments) {
        if (arguments.size() <= 1) {
            return List.of("status", "pull", "require", "remove");
        }
        return switch (arguments.get(0)) {
            case "pull" -> cluster.serviceIds();
            case "require" -> List.of("on", "off");
            default -> List.of();
        };
    }

    private void status(ConsoleOutput output) {
        String address = packs.address();
        if (address.isEmpty()) {
            output.print("No pack, put one at " + packs.path() + " or use 'pack pull <service>'");
            return;
        }
        output.print("Pack: " + address + (packs.required() ? " (required)" : " (optional)"));
    }
}
