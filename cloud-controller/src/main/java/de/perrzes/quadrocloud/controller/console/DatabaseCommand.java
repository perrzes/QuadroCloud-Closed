package de.perrzes.quadrocloud.controller.console;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.ConsoleOutput;
import de.perrzes.quadrocloud.controller.database.DocumentDatabase;
import java.util.List;

final class DatabaseCommand implements ConsoleCommand {
    private final DocumentDatabase database;

    @Inject
    DatabaseCommand(DocumentDatabase database) {
        this.database = database;
    }

    @Override
    public String name() {
        return "db";
    }

    @Override
    public String usage() {
        return "db <collection> [key] [value|-delete]";
    }

    @Override
    public String description() {
        return "Read and change the cloud database";
    }

    @Override
    public void execute(List<String> arguments, ConsoleOutput output) {
        if (arguments.isEmpty()) {
            output.print("Usage: " + usage());
        } else if (arguments.size() == 1) {
            output.print(String.join(", ", database.keys(arguments.get(0))));
        } else if (arguments.size() == 2) {
            output.print(database.get(arguments.get(0), arguments.get(1)).orElse("(not set)"));
        } else if (arguments.get(2).equals("-delete")) {
            database.delete(arguments.get(0), arguments.get(1));
            output.print("Deleted");
        } else {
            String value = String.join(" ", arguments.subList(2, arguments.size()));
            database.put(arguments.get(0), arguments.get(1), value);
            output.print("Saved");
        }
    }
}
