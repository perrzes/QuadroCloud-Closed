package de.perrzes.quadrocloud.controller.console;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.ConsoleOutput;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;
import de.perrzes.quadrocloud.controller.group.GroupRegistry;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class SetCommand implements ConsoleCommand {
    private static final Map<String, String> SETTINGS =
            Map.of(
                    "version", "version",
                    "clients", "minClientVersion",
                    "software", "software",
                    "memory", "memory",
                    "min", "scaling.min",
                    "max", "scaling.max",
                    "spare", "scaling.spare",
                    "static", "persistent",
                    "bedrock", "proxy.bedrock",
                    "consoles", "proxy.consoles");
    private static final Set<String> SWITCHES = Set.of("static", "bedrock", "consoles");
    private static final Set<String> NUMBERS = Set.of("memory", "min", "max", "spare");

    private final GroupFiles files;
    private final ClusterController cluster;

    @Inject
    SetCommand(GroupFiles files, ClusterController cluster) {
        this.files = files;
        this.cluster = cluster;
    }

    @Override
    public String name() {
        return "set";
    }

    @Override
    public String usage() {
        return "set <group> <setting> <value>";
    }

    @Override
    public String description() {
        return "Change version, client versions, software, memory, scaling, static, bedrock";
    }

    @Override
    public void execute(List<String> arguments, ConsoleOutput output) {
        if (arguments.size() != 3 || !SETTINGS.containsKey(arguments.get(1))) {
            output.print("Usage: " + usage() + "  " + SETTINGS.keySet());
            return;
        }
        String group = arguments.get(0);
        String setting = arguments.get(1);
        String text = arguments.get(2);
        if (!files.exists(group)) {
            output.print("Unknown group: " + group);
            return;
        }
        Object value = text;
        if (setting.equals("clients")) {
            boolean off = text.equalsIgnoreCase("off");
            if (!off && !GroupRegistry.isClientVersion(text)) {
                output.print("Use the oldest allowed version, for example 1.19.4, or off");
                return;
            }
            value = off ? "" : text;
        } else if (SWITCHES.contains(setting)) {
            value = Boolean.parseBoolean(text);
        } else if (NUMBERS.contains(setting)) {
            value = Integer.parseInt(text);
        }
        try {
            files.update(group, Map.of(SETTINGS.get(setting), value));
            cluster.reload();
            output.print("Saved, 'restart " + group + "' applies it to running services");
        } catch (IOException e) {
            output.print("Cannot change " + group + ": " + e.getMessage());
        }
    }

    @Override
    public List<String> complete(List<String> arguments) {
        return switch (arguments.size()) {
            case 1 -> cluster.groupNames();
            case 2 -> List.copyOf(SETTINGS.keySet());
            default -> List.of();
        };
    }
}
