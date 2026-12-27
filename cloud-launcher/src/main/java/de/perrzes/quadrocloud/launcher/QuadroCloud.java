package de.perrzes.quadrocloud.launcher;

import de.perrzes.quadrocloud.launcher.setup.FirewallScripts;
import de.perrzes.quadrocloud.launcher.setup.WireGuardConfigs;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class QuadroCloud {
    private static final String USAGE =
            """
            Usage: java -jar quadrocloud.jar [command] [--home <directory>]

              start                    controller, local node and edge (default)
              node                     additional node, configured in node.yml
              edge                     standalone DDoS edge, configured in edge.yml
              setup                    only create the configuration files
              firewall                 write firewall scripts to firewall/
              wireguard <edge-ip>...   write WireGuard configs to wireguard/
              version | help
            """;

    private QuadroCloud() {}

    public static void main(String[] args) {
        List<String> arguments = new ArrayList<>(List.of(args));
        Path home = Path.of("");
        int option = arguments.indexOf("--home");
        if (option >= 0 && option + 1 < arguments.size()) {
            home = Path.of(arguments.get(option + 1));
            arguments.remove(option + 1);
            arguments.remove(option);
        }
        home = home.toAbsolutePath().normalize();
        System.setProperty("quadrocloud.home", home.toString());
        String command = arguments.isEmpty() ? "start" : arguments.remove(0);
        try {
            run(command, arguments, home);
        } catch (IOException | RuntimeException e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(1);
        }
        System.exit(0);
    }

    private static void run(String command, List<String> arguments, Path home) throws IOException {
        Applications applications = new Applications(home);
        switch (command) {
            case "start" -> applications.cluster();
            case "node" -> applications.node();
            case "edge" -> applications.edge();
            case "setup" -> {
                DefaultFiles.createCluster(home);
                System.out.println("Configuration is in " + home);
            }
            case "firewall" -> {
                DefaultFiles.createCluster(home);
                CloudSettings settings = applications.cloudSettings();
                Path directory = FirewallScripts.write(home, settings.edge());
                System.out.println("Review the scripts in " + directory);
            }
            case "wireguard" -> {
                Path directory = WireGuardConfigs.write(home, arguments);
                System.out.println("WireGuard configs written to " + directory);
            }
            case "version" -> System.out.println("QuadroCloud 1.0.0");
            case "help" -> System.out.print(USAGE);
            default -> {
                System.out.print(USAGE);
                throw new IllegalArgumentException("Unknown command: " + command);
            }
        }
    }
}
