package de.perrzes.quadrocloud.launcher;

import de.perrzes.quadrocloud.shield.settings.EdgeSettings;
import de.perrzes.quadrocloud.shield.settings.ShieldSettings;

public record RemoteEdgeSettings(
        String controller, String token, EdgeSettings edge, ShieldSettings shield) {

    public static RemoteEdgeSettings defaults() {
        return new RemoteEdgeSettings("", "", EdgeSettings.defaults(), ShieldSettings.defaults());
    }
}
