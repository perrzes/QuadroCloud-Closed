package de.perrzes.quadrocloud.shield.edge;

import java.net.InetSocketAddress;
import java.util.List;

@FunctionalInterface
public interface UpstreamSource {
    List<InetSocketAddress> upstreams();

    default List<InetSocketAddress> bedrockUpstreams() {
        return List.of();
    }
}
