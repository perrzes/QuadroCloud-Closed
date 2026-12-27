package de.perrzes.quadrocloud.launcher;

import de.perrzes.quadrocloud.node.NodeSettings;
import de.perrzes.quadrocloud.node.software.DownloadSettings;
import java.util.List;

public record RemoteNodeSettings(
        String controller, String token, NodeSettings node, DownloadSettings download) {

    public static RemoteNodeSettings defaults() {
        return new RemoteNodeSettings(
                "http://10.77.0.2:8585",
                "",
                new NodeSettings("node-2", "127.0.0.1", "", 4096, List.of()),
                DownloadSettings.defaults());
    }
}
