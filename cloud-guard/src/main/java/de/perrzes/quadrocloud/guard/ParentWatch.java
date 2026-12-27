package de.perrzes.quadrocloud.guard;

import com.google.inject.Inject;
import java.util.Optional;
import org.bukkit.Server;
import org.bukkit.plugin.Plugin;

public final class ParentWatch {
    private final Plugin plugin;

    @Inject
    ParentWatch(Plugin plugin) {
        this.plugin = plugin;
    }

    void start() {
        String value = System.getenv("QUADRO_PARENT_PID");
        if (value == null || !value.matches("\\d{1,19}")) {
            return;
        }
        Optional<ProcessHandle> parent = ProcessHandle.of(Long.parseLong(value));
        if (parent.isEmpty()) {
            shutdown();
        } else {
            parent.get().onExit().thenRun(this::shutdown);
        }
    }

    private void shutdown() {
        plugin.getLogger().severe("The cloud process is gone, stopping this server");
        Server server = plugin.getServer();
        server.getGlobalRegionScheduler().execute(plugin, server::shutdown);
    }
}
