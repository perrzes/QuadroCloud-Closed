package de.perrzes.quadrocloud.guard;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.block.Block;

@Singleton
public final class Rates {
    private record ChunkKey(UUID world, long chunk, Incidents.Kind kind) {}

    private record PlayerKey(UUID player, Incidents.Kind kind) {}

    private static final class Window {
        private long second;
        private int count;

        synchronized boolean allow(long now, int limit) {
            if (now != second) {
                second = now;
                count = 0;
            }
            return ++count <= limit;
        }
    }

    private final Map<ChunkKey, Window> chunks = new ConcurrentHashMap<>();
    private final Map<PlayerKey, Window> players = new ConcurrentHashMap<>();

    @Inject
    Rates() {}

    boolean allow(Block block, Incidents.Kind kind, int limit) {
        long chunk = ((long) (block.getX() >> 4) << 32) | ((block.getZ() >> 4) & 0xFFFFFFFFL);
        ChunkKey key = new ChunkKey(block.getWorld().getUID(), chunk, kind);
        return limit <= 0
                || chunks.computeIfAbsent(key, ignored -> new Window()).allow(now(), limit);
    }

    boolean allow(UUID player, Incidents.Kind kind, int limit) {
        PlayerKey key = new PlayerKey(player, kind);
        return limit <= 0
                || players.computeIfAbsent(key, ignored -> new Window()).allow(now(), limit);
    }

    void forget(UUID player) {
        players.keySet().removeIf(key -> key.player().equals(player));
    }

    void prune() {
        long limit = now() - 10;
        chunks.values().removeIf(window -> window.second < limit);
        players.values().removeIf(window -> window.second < limit);
    }

    private static long now() {
        return System.nanoTime() / 1_000_000_000L;
    }
}
