package de.perrzes.quadrocloud.launcher;

import de.perrzes.quadrocloud.common.console.Theme;
import de.perrzes.quadrocloud.controller.ControllerSettings;
import de.perrzes.quadrocloud.node.NodeSettings;
import de.perrzes.quadrocloud.node.software.DownloadSettings;
import de.perrzes.quadrocloud.shield.settings.EdgeSettings;
import de.perrzes.quadrocloud.shield.settings.ShieldSettings;
import java.util.List;

public record CloudSettings(
        boolean eula,
        NodeSettings node,
        ControllerSettings controller,
        EdgeSettings edge,
        ShieldSettings shield,
        DownloadSettings download,
        ConsoleSettings console) {

    public record ConsoleSettings(String color) {}

    public static CloudSettings defaults() {
        return new CloudSettings(
                true,
                new NodeSettings("local", "127.0.0.1", "", 4096, List.of()),
                ControllerSettings.defaults(),
                EdgeSettings.defaults(),
                ShieldSettings.defaults(),
                DownloadSettings.defaults(),
                new ConsoleSettings(Theme.DEFAULT_COLOR));
    }
}
