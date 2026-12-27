package de.perrzes.quadrocloud.controller.console;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.api.software.SoftwareType;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.ConsoleOutput;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class CreateCommand implements ConsoleCommand {
    private final GroupFiles files;
    private final ClusterController cluster;

    @Inject
    CreateCommand(GroupFiles files, ClusterController cluster) {
        this.files = files;
        this.cluster = cluster;
    }

    @Override
    public String name() {
        return "create";
    }

    @Override
    public String usage() {
        return "create <name> [software] [version] [static|temp]";
    }

    @Override
    public String description() {
        return "Create a group (default: folia, latest, temp)";
    }

    @Override
    public void execute(List<String> arguments, ConsoleOutput output) {
        if (arguments.isEmpty() || arguments.size() > 4) {
            output.print("Usage: " + usage());
            return;
        }
        String name = arguments.get(0);
        String software = arguments.size() > 1 ? arguments.get(1) : "folia";
        SoftwareType type = SoftwareType.valueOf(software.toUpperCase(Locale.ROOT));
        if (files.exists(name)) {
            output.print(name + " already exists");
            return;
        }
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("software", type.name().toLowerCase(Locale.ROOT));
        values.put("version", arguments.size() > 2 ? arguments.get(2) : "latest");
        values.put("persistent", arguments.size() > 3 && arguments.get(3).equals("static"));
        values.put("memory", type.isProxy() ? 512 : 2048);
        values.put("scaling.min", 0);
        values.put("scaling.max", 1);
        if (type.isPaperBased()) {
            values.put("minClientVersion", "1.19.4");
        }
        try {
            files.update(name, values);
            cluster.reload();
            output.print("Created " + name + ", 'start " + name + "' starts it");
        } catch (IOException e) {
            output.print("Cannot create " + name + ": " + e.getMessage());
        }
    }
}
