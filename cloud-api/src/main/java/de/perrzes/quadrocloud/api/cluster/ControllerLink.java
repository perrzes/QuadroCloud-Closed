package de.perrzes.quadrocloud.api.cluster;

import java.io.IOException;
import java.nio.file.Path;

public interface ControllerLink {
    NodeInstructions heartbeat(NodeHeartbeat heartbeat) throws IOException, InterruptedException;

    default void syncTemplate(String name, Path templateDirectory)
            throws IOException, InterruptedException {}
}
