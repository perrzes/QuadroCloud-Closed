package de.perrzes.quadrocloud.controller.console;

import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.ConsoleOutput;
import java.util.List;

public final class ShutdownCommand implements ConsoleCommand {
    @Override
    public String name() {
        return "shutdown";
    }

    @Override
    public String usage() {
        return "shutdown";
    }

    @Override
    public String description() {
        return "Stop all local services and exit";
    }

    @Override
    public void execute(List<String> arguments, ConsoleOutput output) {
        output.print("Shutting down");
        output.exit();
    }
}
