package de.perrzes.quadrocloud.velocity;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import com.velocitypowered.api.proxy.server.ServerInfo;
import de.perrzes.quadrocloud.api.proxy.BackendServer;
import de.perrzes.quadrocloud.api.proxy.ProxySyncResponse;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;

@Singleton
public final class ServerSynchronizer implements Runnable {
    private final ProxyServer proxy;
    private final ControllerClient controller;
    private final Logger logger;
    private final PackOffers packs;
    private final Map<String, BackendServer> servers = new ConcurrentHashMap<>();
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile boolean connected = true;
    private volatile boolean maintenance;

    @Inject
    ServerSynchronizer(
            ProxyServer proxy, ControllerClient controller, Logger logger, PackOffers packs) {
        this.proxy = proxy;
        this.controller = controller;
        this.logger = logger;
        this.packs = packs;
    }

    @Override
    public void run() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        try {
            ProxySyncResponse response = controller.sync(proxy.getPlayerCount(), playerCounts());
            apply(response.servers());
            maintenance = response.maintenance();
            packs.update(response.pack());
            connected = true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            if (connected) {
                connected = false;
                logger.warn("Cannot reach the controller: {}", e.getMessage());
            }
        } finally {
            running.set(false);
        }
    }

    boolean maintenance() {
        return maintenance;
    }

    private Map<String, Integer> playerCounts() {
        Map<String, Integer> counts = new HashMap<>();
        for (RegisteredServer server : proxy.getAllServers()) {
            int connected = server.getPlayersConnected().size();
            if (connected > 0) {
                counts.put(server.getServerInfo().getName(), connected);
            }
        }
        return counts;
    }

    List<BackendServer> servers() {
        return List.copyOf(servers.values());
    }

    Optional<String> oldestClientVersion(String server) {
        return Optional.ofNullable(servers.get(server)).map(BackendServer::minClientVersion);
    }

    private void apply(List<BackendServer> current) {
        for (BackendServer server : current) {
            servers.put(server.name(), server);
            register(
                    new ServerInfo(
                            server.name(), new InetSocketAddress(server.host(), server.port())));
        }
        List<String> names = current.stream().map(BackendServer::name).toList();
        for (String name : List.copyOf(servers.keySet())) {
            if (!names.contains(name)) {
                servers.remove(name);
                proxy.getServer(name)
                        .map(RegisteredServer::getServerInfo)
                        .ifPresent(proxy::unregisterServer);
                logger.info("Removed server {}", name);
            }
        }
    }

    private void register(ServerInfo info) {
        ServerInfo existing =
                proxy.getServer(info.getName()).map(RegisteredServer::getServerInfo).orElse(null);
        if (info.equals(existing)) {
            return;
        }
        if (existing != null) {
            proxy.unregisterServer(existing);
        }
        proxy.registerServer(info);
        logger.info("Added server {}", info.getName());
    }
}
