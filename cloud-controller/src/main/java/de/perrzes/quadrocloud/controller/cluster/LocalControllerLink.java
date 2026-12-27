package de.perrzes.quadrocloud.controller.cluster;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.api.cluster.ControllerLink;
import de.perrzes.quadrocloud.api.cluster.NodeHeartbeat;
import de.perrzes.quadrocloud.api.cluster.NodeInstructions;

@Singleton
public final class LocalControllerLink implements ControllerLink {
    private final ClusterController cluster;

    @Inject
    LocalControllerLink(ClusterController cluster) {
        this.cluster = cluster;
    }

    @Override
    public NodeInstructions heartbeat(NodeHeartbeat heartbeat) {
        return cluster.heartbeat(heartbeat);
    }
}
