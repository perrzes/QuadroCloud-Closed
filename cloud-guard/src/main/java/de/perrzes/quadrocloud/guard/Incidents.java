package de.perrzes.quadrocloud.guard;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.logging.Logger;
import org.bukkit.plugin.Plugin;

@Singleton
public final class Incidents {
    private static final long LOG_PAUSE_NANOS = 30_000_000_000L;

    public enum Kind {
        ENTITIES("entity spawns"),
        REDSTONE("redstone clocks"),
        PISTONS("piston spam"),
        DISPENSERS("dispenser spam"),
        EXPLOSIONS("explosion chains"),
        COMMANDS("command spam"),
        TAB_COMPLETE("tab completion spam"),
        RECIPES("recipe book spam"),
        PROJECTILES("projectile spam"),
        BOOKS("oversized books"),
        SIGNS("oversized signs"),
        ITEMS("oversized items");

        private final String label;

        Kind(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    private final Logger logger;
    private final Map<Kind, LongAdder> counts = new EnumMap<>(Kind.class);
    private final Map<String, Long> logged = new ConcurrentHashMap<>();

    @Inject
    Incidents(Plugin plugin) {
        this.logger = plugin.getLogger();
        for (Kind kind : Kind.values()) {
            counts.put(kind, new LongAdder());
        }
    }

    public void record(Kind kind, String where) {
        counts.get(kind).increment();
        long now = System.nanoTime();
        Long last = logged.get(kind + where);
        if (last == null || now - last > LOG_PAUSE_NANOS) {
            logged.put(kind + where, now);
            logger.warning("Blocked " + kind.label() + " (" + where + ")");
        }
    }

    public long count(Kind kind) {
        return counts.get(kind).sum();
    }

    void prune() {
        long now = System.nanoTime();
        logged.values().removeIf(at -> now - at > LOG_PAUSE_NANOS);
    }
}
