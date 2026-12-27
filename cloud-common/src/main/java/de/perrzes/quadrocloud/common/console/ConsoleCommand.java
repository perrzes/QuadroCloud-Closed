package de.perrzes.quadrocloud.common.console;

import java.util.List;

public interface ConsoleCommand {
    String name();

    String usage();

    String description();

    void execute(List<String> arguments, ConsoleOutput output);

    default List<String> complete(List<String> arguments) {
        return List.of();
    }
}
