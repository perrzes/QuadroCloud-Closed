package de.perrzes.quadrocloud.shield.edge;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Singleton
final class BedrockRoutes {
    private static final long STICKY_MILLIS = 600_000;
    private static final long SIGNALED_MILLIS = 120_000;
    private static final int MAX_ROUTES = 100_000;

    private record Route(InetSocketAddress upstream, long usedAt, long signaledAt) {}

    private final Clock clock;
    private final Map<InetAddress, Route> routes = new ConcurrentHashMap<>();
    private volatile List<InetSocketAddress> upstreams = List.of();

    @Inject
    BedrockRoutes(Clock clock) {
        this.clock = clock;
    }

    void update(List<InetSocketAddress> healthy) {
        upstreams = List.copyOf(healthy);
    }

    Optional<InetSocketAddress> signal(InetAddress client) {
        long now = clock.millis();
        if (routes.size() >= MAX_ROUTES && !routes.containsKey(client)) {
            return Optional.empty();
        }
        Route route =
                routes.compute(
                        client,
                        (key, current) -> {
                            InetSocketAddress upstream =
                                    current != null && upstreams.contains(current.upstream())
                                            ? current.upstream()
                                            : choose(client);
                            return upstream == null ? null : new Route(upstream, now, now);
                        });
        return Optional.ofNullable(route).map(Route::upstream);
    }

    Optional<InetSocketAddress> media(InetAddress client) {
        long now = clock.millis();
        Route route = routes.get(client);
        return route != null && now - route.signaledAt() <= SIGNALED_MILLIS
                ? Optional.of(route.upstream())
                : Optional.empty();
    }

    void touch(InetAddress client) {
        long now = clock.millis();
        routes.computeIfPresent(client, (key, route) -> new Route(route.upstream(), now, now));
    }

    void prune() {
        long now = clock.millis();
        routes.values().removeIf(route -> now - route.usedAt() > STICKY_MILLIS);
    }

    private InetSocketAddress choose(InetAddress client) {
        List<InetSocketAddress> current = upstreams;
        return current.isEmpty()
                ? null
                : current.get(Math.floorMod(client.hashCode(), current.size()));
    }
}
