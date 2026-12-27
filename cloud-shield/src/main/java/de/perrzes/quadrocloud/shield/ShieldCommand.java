package de.perrzes.quadrocloud.shield;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.ConsoleOutput;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import de.perrzes.quadrocloud.shield.edge.EdgeServer;
import de.perrzes.quadrocloud.shield.engine.ShieldEngine;
import de.perrzes.quadrocloud.shield.engine.ShieldStats;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.List;

final class ShieldCommand implements ConsoleCommand {
    private final ShieldEngine shield;
    private final EdgeServer edge;

    @Inject
    ShieldCommand(ShieldEngine shield, EdgeServer edge) {
        this.shield = shield;
        this.edge = edge;
    }

    @Override
    public String name() {
        return "shield";
    }

    @Override
    public String usage() {
        return "shield [attack|ban|unban|bans]";
    }

    @Override
    public String description() {
        return "Protection status, attack mode and bans";
    }

    @Override
    public void execute(List<String> arguments, ConsoleOutput output) {
        String action = arguments.isEmpty() ? "status" : arguments.get(0);
        switch (action) {
            case "status" -> printStatus(output);
            case "bans" -> shield.bans().forEach(output::print);
            case "attack" -> attack(argument(arguments, 1), output);
            case "ban" -> {
                long minutes = arguments.size() > 2 ? Long.parseLong(arguments.get(2)) : 60;
                shield.ban(address(argument(arguments, 1)), Duration.ofMinutes(minutes));
                output.print("Banned for " + minutes + " minutes.");
            }
            case "unban" ->
                    output.print(
                            shield.unban(address(argument(arguments, 1)))
                                    ? "Unbanned."
                                    : "That address was not banned.");
            default -> output.print("Usage: " + usage());
        }
    }

    @Override
    public List<String> complete(List<String> arguments) {
        if (arguments.size() <= 1) {
            return List.of("status", "attack", "ban", "unban", "bans");
        }
        return arguments.get(0).equals("attack") ? List.of("on", "off", "auto") : List.of();
    }

    private void printStatus(ConsoleOutput output) {
        ShieldStats stats = shield.stats();
        output.print(
                "Attack mode: "
                        + (stats.underAttack() ? "ACTIVE" : "off")
                        + " | open: "
                        + stats.open()
                        + " | accepted: "
                        + stats.accepted()
                        + " | dropped: "
                        + stats.dropped()
                        + " | kicked: "
                        + stats.kicked()
                        + " | verified: "
                        + stats.verified()
                        + " | trusted: "
                        + stats.trusted()
                        + " | banned: "
                        + stats.banned()
                        + " | bedrock: "
                        + edge.bedrockSessions());
    }

    private void attack(String mode, ConsoleOutput output) {
        switch (mode) {
            case "on" -> shield.forceAttack(true);
            case "off" -> shield.forceAttack(false);
            case "auto" -> shield.forceAttack(null);
            default -> throw new IllegalArgumentException("Usage: shield attack on|off|auto");
        }
        output.print("Attack mode set to " + mode + ".");
    }

    private String argument(List<String> arguments, int index) {
        if (arguments.size() <= index) {
            throw new IllegalArgumentException("Usage: " + usage());
        }
        return arguments.get(index);
    }

    private static InetAddress address(String text) {
        try {
            return NetworkAddresses.literal(text);
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }
}
