package de.perrzes.quadrocloud.controller.cluster;

import de.perrzes.quadrocloud.api.cluster.ServiceReport;
import de.perrzes.quadrocloud.api.group.GroupDefinition;
import de.perrzes.quadrocloud.api.service.ServiceState;
import java.util.HashMap;
import java.util.Map;

final class ServiceRecord {
    private final String id;
    private final int index;
    private final String node;
    private final boolean manual;
    private GroupDefinition definition;
    private long generation;
    private boolean stopRequested;
    private ServiceState state = ServiceState.PENDING;
    private String host = "";
    private int port;
    private int bedrockPort;
    private int players;
    private int cpuPercent;
    private long busyAt;
    private final Map<String, Integer> connectedByProxy = new HashMap<>();

    ServiceRecord(
            String id,
            int index,
            String node,
            GroupDefinition definition,
            long generation,
            boolean manual,
            long now) {
        this.id = id;
        this.index = index;
        this.node = node;
        this.definition = definition;
        this.generation = generation;
        this.manual = manual;
        this.busyAt = now;
    }

    void apply(ServiceReport report, long now) {
        state = report.state();
        host = report.host();
        port = report.port();
        bedrockPort = report.bedrockPort();
        players = report.players();
        cpuPercent = report.cpuPercent();
        if (players > 0 || state != ServiceState.RUNNING) {
            busyAt = now;
        }
    }

    void restart(long nextGeneration, GroupDefinition nextDefinition, long now) {
        generation = nextGeneration;
        definition = nextDefinition;
        stopRequested = false;
        state = ServiceState.PENDING;
        players = 0;
        cpuPercent = 0;
        busyAt = now;
        connectedByProxy.clear();
    }

    void observe(String proxy, int connected, long now) {
        if (connected > 0) {
            connectedByProxy.put(proxy, connected);
            busyAt = now;
        } else {
            connectedByProxy.remove(proxy);
        }
    }

    void forget(String proxy) {
        connectedByProxy.remove(proxy);
    }

    void requestStop() {
        stopRequested = true;
    }

    boolean isActive() {
        return !stopRequested && !state.isFinished();
    }

    boolean isRunning() {
        return !stopRequested && state == ServiceState.RUNNING;
    }

    long idleMillis(long now) {
        return now - busyAt;
    }

    String id() {
        return id;
    }

    int index() {
        return index;
    }

    String node() {
        return node;
    }

    String group() {
        return definition.name();
    }

    GroupDefinition definition() {
        return definition;
    }

    boolean manual() {
        return manual;
    }

    long generation() {
        return generation;
    }

    boolean stopRequested() {
        return stopRequested;
    }

    ServiceState state() {
        return state;
    }

    String host() {
        return host;
    }

    int port() {
        return port;
    }

    int bedrockPort() {
        return bedrockPort;
    }

    int players() {
        int connected = connectedByProxy.values().stream().mapToInt(Integer::intValue).sum();
        return Math.max(players, connected);
    }

    int cpuPercent() {
        return cpuPercent;
    }
}
