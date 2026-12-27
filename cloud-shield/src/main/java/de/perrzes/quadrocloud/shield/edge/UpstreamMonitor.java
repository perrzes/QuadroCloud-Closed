package de.perrzes.quadrocloud.shield.edge;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.common.minecraft.ServerListPing;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import de.perrzes.quadrocloud.shield.settings.EdgeSettings;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
final class UpstreamMonitor {
    private static final Logger LOGGER = LoggerFactory.getLogger(UpstreamMonitor.class);
    private static final int PING_TIMEOUT_MILLIS = 1500;

    private final UpstreamSource source;
    private final UpstreamRegistry registry;
    private final StatusResponder statusResponder;
    private final BedrockRoutes bedrockRoutes;
    private final boolean bedrock;
    private final List<InetSocketAddress> fixedBedrock;
    private ScheduledExecutorService executor;

    @Inject
    UpstreamMonitor(
            UpstreamSource source,
            UpstreamRegistry registry,
            StatusResponder statusResponder,
            BedrockRoutes bedrockRoutes,
            EdgeSettings settings) {
        this.source = source;
        this.registry = registry;
        this.statusResponder = statusResponder;
        this.bedrockRoutes = bedrockRoutes;
        this.bedrock = settings.bedrock().enabled();
        this.fixedBedrock =
                settings.bedrock().upstreams().stream()
                        .map(address -> NetworkAddresses.parse(address, 19132))
                        .toList();
    }

    void start() {
        executor =
                Executors.newSingleThreadScheduledExecutor(
                        Thread.ofPlatform().name("edge-monitor").daemon().factory());
        executor.scheduleWithFixedDelay(this::refreshSafely, 0, 2, TimeUnit.SECONDS);
    }

    void stop() {
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    void refresh() {
        List<InetSocketAddress> wanted = source.upstreams();
        registry.retain(wanted);
        for (InetSocketAddress address : wanted) {
            Upstream upstream = registry.upstream(address);
            try {
                upstream.update(ServerListPing.ping(address, PING_TIMEOUT_MILLIS, true));
            } catch (IOException e) {
                upstream.markUnhealthy();
            }
        }
        statusResponder.invalidate();
        if (bedrock) {
            List<InetSocketAddress> candidates =
                    fixedBedrock.isEmpty() ? source.bedrockUpstreams() : fixedBedrock;
            bedrockRoutes.update(candidates.stream().filter(UpstreamMonitor::accepts).toList());
        }
    }

    private static boolean accepts(InetSocketAddress address) {
        try (Socket socket = new Socket()) {
            socket.connect(address, PING_TIMEOUT_MILLIS);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private void refreshSafely() {
        try {
            refresh();
        } catch (RuntimeException e) {
            LOGGER.error("Upstream refresh failed", e);
        }
    }
}
