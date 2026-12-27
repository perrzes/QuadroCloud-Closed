package de.perrzes.quadrocloud.guard;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

@Singleton
public final class HealthMonitor {
    private static final Path STATUS_FILE = Path.of("quadro-guard.status");
    private static final int MEMORY_STRIKES = 60;
    private static final long TPS_WARNING_PAUSE_MILLIS = 60_000;

    private final Plugin plugin;
    private final Server server;
    private final Logger logger;
    private final GuardSettings.Health limits;
    private final Rates rates;
    private final Incidents incidents;
    private final boolean folia = regionized();
    private final Map<UUID, Long> pending = new ConcurrentHashMap<>();
    private final Map<UUID, Double> regionTps = new ConcurrentHashMap<>();
    private volatile List<Player> players = List.of();
    private volatile long tickedAt = System.currentTimeMillis();
    private volatile String restartReason = "";
    private volatile boolean stopping;
    private long warnedAt;
    private int memoryStrikes;
    private int seconds;

    @Inject
    HealthMonitor(Plugin plugin, GuardSettings settings, Rates rates, Incidents incidents) {
        this.plugin = plugin;
        this.server = plugin.getServer();
        this.logger = plugin.getLogger();
        this.limits = settings.health();
        this.rates = rates;
        this.incidents = incidents;
    }

    void start() {
        server.getGlobalRegionScheduler()
                .runAtFixedRate(
                        plugin,
                        task -> {
                            players = List.copyOf(server.getOnlinePlayers());
                            tickedAt = System.currentTimeMillis();
                        },
                        1,
                        20);
        server.getAsyncScheduler().runAtFixedRate(plugin, task -> check(), 1, 1, TimeUnit.SECONDS);
    }

    synchronized void stopping() {
        stopping = true;
        write();
    }

    double worstRegionTps() {
        return regionTps.values().stream().mapToDouble(Double::doubleValue).min().orElse(20);
    }

    private synchronized void check() {
        if (stopping) {
            return;
        }
        long now = System.currentTimeMillis();
        List<Player> current = players;
        for (Player player : current) {
            probe(player, now);
        }
        pending.keySet()
                .removeIf(id -> current.stream().noneMatch(p -> p.getUniqueId().equals(id)));
        regionTps
                .keySet()
                .removeIf(id -> current.stream().noneMatch(p -> p.getUniqueId().equals(id)));
        checkMemory();
        checkTps(now);
        if (++seconds % 30 == 0) {
            rates.prune();
            incidents.prune();
        }
        write();
    }

    private void probe(Player player, long now) {
        UUID id = player.getUniqueId();
        Long since = pending.get(id);
        if (since == null) {
            pending.put(id, now);
            player.getScheduler().run(plugin, task -> answered(player), () -> pending.remove(id));
            return;
        }
        long stalled = (now - since) / 1000;
        if (stalled == limits.stalledRegionWarnSeconds()) {
            logger.severe(
                    "The region of " + player.getName() + " has not ticked for " + stalled + "s");
        }
        if (stalled >= limits.stalledRegionRestartSeconds()) {
            requestRestart("a region stopped ticking");
        }
    }

    private void answered(Player player) {
        pending.remove(player.getUniqueId());
        if (!folia) {
            return;
        }
        Location location = player.getLocation();
        double[] tps = server.getRegionTPS(location);
        if (tps != null && tps.length > 0) {
            regionTps.put(player.getUniqueId(), tps[0]);
        }
    }

    private void checkMemory() {
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        long max = heap.getMax();
        boolean full = max > 0 && heap.getUsed() * 100 / max >= limits.restartAtMemoryPercent();
        memoryStrikes = full ? memoryStrikes + 1 : 0;
        if (memoryStrikes >= MEMORY_STRIKES) {
            requestRestart("the memory is exhausted");
        }
    }

    private void checkTps(long now) {
        double worst = folia ? worstRegionTps() : server.getTPS()[0];
        if (worst < limits.warnBelowRegionTps() && now - warnedAt > TPS_WARNING_PAUSE_MILLIS) {
            warnedAt = now;
            logger.warning(String.format("A region runs at %.1f TPS", worst));
        }
    }

    private void requestRestart(String reason) {
        if (restartReason.isEmpty()) {
            restartReason = reason;
            logger.severe("Requesting a restart from the cloud: " + reason);
        }
    }

    private void write() {
        String status =
                "time="
                        + tickedAt
                        + "\nplayers="
                        + players.size()
                        + "\nstopping="
                        + stopping
                        + "\nrestart="
                        + restartReason
                        + "\n";
        Path partial = STATUS_FILE.resolveSibling(STATUS_FILE + ".tmp");
        try {
            Files.writeString(partial, status, StandardCharsets.UTF_8);
            Files.move(
                    partial,
                    STATUS_FILE,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            logger.fine("Cannot write the status file: " + e.getMessage());
        }
    }

    private static boolean regionized() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
