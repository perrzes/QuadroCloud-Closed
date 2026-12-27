package de.perrzes.quadrocloud.controller.cluster;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.api.group.GroupDefinition;
import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;

@Singleton
final class NodeSelector {
    static final int MEMORY_OVERHEAD = 384;

    private final ClusterSettings settings;

    @Inject
    NodeSelector(ClusterSettings settings) {
        this.settings = settings;
    }

    Optional<NodeRecord> select(
            GroupDefinition group,
            Collection<NodeRecord> nodes,
            Collection<ServiceRecord> services) {
        String required = group.node();
        if (required.isEmpty() && group.persistent()) {
            required = settings.localNode();
            if (required.isEmpty()) {
                return Optional.empty();
            }
        }
        String wanted = required;
        return nodes.stream()
                .filter(node -> wanted.isEmpty() || node.name().equals(wanted))
                .filter(node -> free(node, services) >= group.memory() + MEMORY_OVERHEAD)
                .max(Comparator.comparingInt(node -> free(node, services)));
    }

    static int used(NodeRecord node, Collection<ServiceRecord> services) {
        return services.stream()
                .filter(service -> service.node().equals(node.name()))
                .filter(service -> !service.state().isFinished())
                .mapToInt(service -> service.definition().memory() + MEMORY_OVERHEAD)
                .sum();
    }

    private static int free(NodeRecord node, Collection<ServiceRecord> services) {
        return node.maxMemory() - used(node, services);
    }
}
