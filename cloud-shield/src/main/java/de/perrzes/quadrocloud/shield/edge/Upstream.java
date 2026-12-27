package de.perrzes.quadrocloud.shield.edge;

import de.perrzes.quadrocloud.common.minecraft.ServerListPing;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;

final class Upstream {
    private final InetSocketAddress address;
    private final AtomicInteger connections = new AtomicInteger();
    private volatile boolean healthy;
    private volatile ServerListPing.Result status;

    Upstream(InetSocketAddress address) {
        this.address = address;
    }

    InetSocketAddress address() {
        return address;
    }

    boolean healthy() {
        return healthy;
    }

    ServerListPing.Result status() {
        return status;
    }

    int connections() {
        return connections.get();
    }

    void connectionOpened() {
        connections.incrementAndGet();
    }

    void connectionClosed() {
        connections.decrementAndGet();
    }

    void update(ServerListPing.Result result) {
        status = result;
        healthy = true;
    }

    void markUnhealthy() {
        healthy = false;
    }
}
