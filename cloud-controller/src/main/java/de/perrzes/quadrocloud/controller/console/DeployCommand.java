package de.perrzes.quadrocloud.controller.console;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.ConsoleOutput;
import de.perrzes.quadrocloud.common.inject.HomeDirectory;
import de.perrzes.quadrocloud.common.io.FileOperations;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

final class DeployCommand implements ConsoleCommand {
    private static final Set<String> SKIPPED_FOLDERS =
            Set.of("logs", "cache", "libraries", "versions", "crash-reports");
    private static final Set<String> SKIPPED_FILES =
            Set.of("forwarding.secret", "paper-global.yml", "session.lock");

    private final Path home;
    private final ClusterController cluster;

    @Inject
    DeployCommand(@HomeDirectory Path home, ClusterController cluster) {
        this.home = home;
        this.cluster = cluster;
    }

    @Override
    public String name() {
        return "deploy";
    }

    @Override
    public String usage() {
        return "deploy <service> <template>";
    }

    @Override
    public String description() {
        return "Copy a local service into a template";
    }

    @Override
    public void execute(List<String> arguments, ConsoleOutput output) {
        if (arguments.size() != 2
                || !arguments.stream().allMatch(value -> value.matches("[A-Za-z0-9_-]{1,40}"))) {
            output.print("Usage: " + usage());
            return;
        }
        Path source = home.resolve("services").resolve("temp").resolve(arguments.get(0));
        if (!Files.isDirectory(source)) {
            source = home.resolve("services").resolve("static").resolve(arguments.get(0));
        }
        if (!Files.isDirectory(source)) {
            output.print("No local service " + arguments.get(0));
            return;
        }
        try {
            FileOperations.copyTree(
                    source,
                    home.resolve("templates").resolve(arguments.get(1)),
                    DeployCommand::included);
            output.print("Copied " + arguments.get(0) + " to templates/" + arguments.get(1));
        } catch (IOException e) {
            output.print("Deploy failed: " + e.getMessage());
        }
    }

    @Override
    public List<String> complete(List<String> arguments) {
        return arguments.size() == 1 ? cluster.serviceIds() : List.of();
    }

    private static boolean included(Path relative) {
        String file = relative.getFileName().toString();
        return !SKIPPED_FOLDERS.contains(relative.getName(0).toString())
                && !SKIPPED_FILES.contains(file)
                && !file.startsWith(".quadro");
    }
}
