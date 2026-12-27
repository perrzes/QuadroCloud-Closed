package de.perrzes.quadrocloud.velocity;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import de.perrzes.quadrocloud.api.proxy.BackendServer;
import java.time.Duration;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Singleton
public final class LobbySelector {
    private static final long AVOID_MILLIS = Duration.ofSeconds(30).toMillis();

    private final ProxyServer proxy;
    private final ServerSynchronizer synchronizer;
    private final Map<UUID, Map<String, Long>> failures = new ConcurrentHashMap<>();

    @Inject
    LobbySelector(ProxyServer proxy, ServerSynchronizer synchronizer) {
        this.proxy = proxy;
        this.synchronizer = synchronizer;
    }

    public Optional<RegisteredServer> select(UUID player) {
        Map<String, Long> avoided = failures.getOrDefault(player, Map.of());
        long now = System.currentTimeMillis();
        return synchronizer.servers().stream()
                .filter(BackendServer::lobby)
                .filter(server -> avoided.getOrDefault(server.name(), 0L) < now)
                .flatMap(server ->
                        proxy.getServer(server.name()).stream()
                                .filter(found ->
                                        found.getPlayersConnected().size() < server.maxPlayers()))
                .min(Comparator.comparingInt(server -> server.getPlayersConnected().size()));
    }

    public boolean isLobby(String name) {
        return synchronizer.servers().stream()
                .anyMatch(server -> server.lobby() && server.name().equals(name));
    }

    void avoid(UUID player, String server) {
        failures.computeIfAbsent(player, ignored -> new ConcurrentHashMap<>())
                .put(server, System.currentTimeMillis() + AVOID_MILLIS);
    }

    void forget(UUID player) {
        failures.remove(player);
    }
}
