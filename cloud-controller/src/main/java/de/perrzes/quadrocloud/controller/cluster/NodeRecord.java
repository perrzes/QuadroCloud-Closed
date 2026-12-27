package de.perrzes.quadrocloud.controller.cluster;

import de.perrzes.quadrocloud.api.cluster.NodeHeartbeat;

final class NodeRecord {
    private final String name;
    private String address = "";
    private int maxMemory;
    private int processors;
    private long lastSeen;

    NodeRecord(String name) {
        this.name = name;
    }

    void update(NodeHeartbeat heartbeat, long now) {
        address = heartbeat.address();
        maxMemory = heartbeat.maxMemory();
        processors = heartbeat.processors();
        lastSeen = now;
    }

    String name() {
        return name;
    }

    String address() {
        return address;
    }

    int maxMemory() {
        return maxMemory;
    }

    int processors() {
        return processors;
    }

    long lastSeen() {
        return lastSeen;
    }
}
