package de.perrzes.quadrocloud.guard;

import com.google.inject.Inject;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;

public final class GuardCommand implements CommandExecutor {
    private static final TextColor BRAND = TextColor.color(0xFF7A1A);

    private final Incidents incidents;
    private final HealthMonitor health;

    @Inject
    GuardCommand(Incidents incidents, HealthMonitor health) {
        this.incidents = incidents;
        this.health = health;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        sender.sendMessage(Component.text("QuadroGuard", BRAND));
        sender.sendMessage(
                Component.text(
                        String.format("Schlechteste Region: %.1f TPS", health.worstRegionTps()),
                        NamedTextColor.GRAY));
        long total = 0;
        for (Incidents.Kind kind : Incidents.Kind.values()) {
            long count = incidents.count(kind);
            total += count;
            if (count > 0) {
                sender.sendMessage(
                        Component.text(kind.label() + ": " + count, NamedTextColor.WHITE));
            }
        }
        if (total == 0) {
            sender.sendMessage(Component.text("Bisher nichts blockiert.", NamedTextColor.GREEN));
        }
        return true;
    }
}
