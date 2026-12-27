package de.perrzes.quadrocloud.node;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.api.cluster.ConsoleInput;
import de.perrzes.quadrocloud.api.cluster.ControllerLink;
import de.perrzes.quadrocloud.api.cluster.NodeHeartbeat;
import de.perrzes.quadrocloud.api.cluster.NodeInstructions;
import de.perrzes.quadrocloud.api.cluster.ServiceAssignment;
import de.perrzes.quadrocloud.api.cluster.ServiceReport;
import de.perrzes.quadrocloud.node.service.ManagedService;
import de.perrzes.quadrocloud.node.service.ManagedServiceFactory;
import de.perrzes.quadrocloud.node.service.OrphanCleaner;
import java.io.IOException;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public final class NodeAgent {
    private static final Logger LOGGER = LoggerFactory.getLogger(NodeAgent.class);
    private static final long PROXY_STOP_MILLIS = 20_000;
    private static final long SERVER_STOP_MILLIS = 120_000;

    private final ControllerLink controller;
    private final NodeSettings settings;
    private final ManagedServiceFactory factory;
    private final OrphanCleaner orphanCleaner;
    private final Map<String, ManagedService> services = new ConcurrentHashMap<>();
    private final Map<String, long[]> logCursors = new HashMap<>();
    private ScheduledExecutorService scheduler;
    private boolean connected = true;

    @Inject
    NodeAgent(
            ControllerLink controller,
            NodeSettings settings,
            ManagedServiceFactory factory,
            OrphanCleaner orphanCleaner) {
        this.controller = controller;
        this.settings = settings;
        this.factory = factory;
        this.orphanCleaner = orphanCleaner;
    }

    public void start() {
        orphanCleaner.clean();
        scheduler =
                Executors.newSingleThreadScheduledExecutor(
                        Thread.ofPlatform().name("node-agent").factory());
        scheduler.scheduleWithFixedDelay(this::tick, 0, 1, TimeUnit.SECONDS);
    }

    public void stop() {
        if (scheduler != null) {
            scheduler.shutdown();
            try {
                scheduler.awaitTermination(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        List<ManagedService> proxies =
                services.values().stream()
                        .filter(service -> service.assignment().group().isProxy())
                        .toList();
        proxies.forEach(ManagedService::stop);
        await(proxies, PROXY_STOP_MILLIS);
        services.values().forEach(ManagedService::stop);
        await(services.values(), SERVER_STOP_MILLIS);
        services.values().forEach(ManagedService::kill);
    }

    private void tick() {
        try {
            apply(controller.heartbeat(heartbeat()));
            if (!connected) {
                LOGGER.info("Connection to the controller restored");
                connected = true;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            if (connected) {
                LOGGER.warn("Controller unreachable: {}", e.getMessage());
                connected = false;
            }
        } catch (RuntimeException e) {
            LOGGER.error("Node tick failed", e);
        }
    }

    private NodeHeartbeat heartbeat() {
        List<ServiceReport> reports =
                services.values().stream().map(ManagedService::report).toList();
        Map<String, List<String>> logs = new LinkedHashMap<>();
        logCursors.forEach((id, cursor) -> {
            ManagedService service = services.get(id);
            if (service != null) {
                List<String> lines = service.logSince(cursor);
                if (!lines.isEmpty()) {
                    logs.put(id, lines);
                }
            }
        });
        return new NodeHeartbeat(
                settings.name(),
                settings.address(),
                settings.maxMemory(),
                Runtime.getRuntime().availableProcessors(),
                reports,
                logs);
    }

    private void apply(NodeInstructions instructions) {
        Set<String> wanted = new HashSet<>();
        for (ServiceAssignment assignment : instructions.services()) {
            wanted.add(assignment.id());
            ManagedService existing = services.get(assignment.id());
            if (existing != null) {
                if (existing.assignment().generation() == assignment.generation()) {
                    continue;
                }
                if (!existing.isFinished()) {
                    existing.stop();
                    continue;
                }
            }
            ManagedService service = factory.create(assignment);
            services.put(assignment.id(), service);
            logCursors.remove(assignment.id());
            service.start();
        }
        services.values()
                .removeIf(service -> {
                    if (wanted.contains(service.assignment().id())) {
                        return false;
                    }
                    if (service.isFinished()) {
                        return true;
                    }
                    service.stop();
                    return false;
                });
        for (ConsoleInput input : instructions.commands()) {
            ManagedService service = services.get(input.service());
            if (service != null) {
                service.send(input.line());
            }
        }
        logCursors.keySet().retainAll(instructions.watchedServices());
        instructions
                .watchedServices()
                .forEach(id -> logCursors.computeIfAbsent(id, ignored -> new long[] {-1}));
    }

    private static void await(Collection<ManagedService> stopping, long millis) {
        long deadline = System.currentTimeMillis() + millis;
        while (System.currentTimeMillis() < deadline
                && !stopping.stream().allMatch(ManagedService::isFinished)) {
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}
