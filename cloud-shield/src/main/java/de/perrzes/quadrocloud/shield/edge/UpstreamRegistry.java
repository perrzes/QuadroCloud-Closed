package de.perrzes.quadrocloud.shield.edge;

import com.google.inject.Singleton;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Singleton
final class UpstreamRegistry {
    private final Map<InetSocketAddress, Upstream> upstreams = new ConcurrentHashMap<>();

    Upstream upstream(InetSocketAddress address) {
        return upstreams.computeIfAbsent(address, Upstream::new);
    }

    void retain(Collection<InetSocketAddress> addresses) {
        upstreams.keySet().retainAll(addresses);
    }

    Collection<Upstream> all() {
        return upstreams.values();
    }

    List<Upstream> candidates() {
        List<Upstream> healthy = upstreams.values().stream().filter(Upstream::healthy).toList();
        List<Upstream> result = new ArrayList<>(healthy.isEmpty() ? upstreams.values() : healthy);
        result.sort(Comparator.comparingInt(Upstream::connections));
        return result;
    }
}
