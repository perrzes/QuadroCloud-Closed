package de.perrzes.quadrocloud.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.network.ProtocolVersion;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.server.RegisteredServer;
import java.util.Arrays;
import net.kyori.adventure.text.Component;

public final class VersionGate {
    private final ServerSynchronizer synchronizer;

    @Inject
    VersionGate(ServerSynchronizer synchronizer) {
        this.synchronizer = synchronizer;
    }

    @Subscribe
    public void onPreConnect(ServerPreConnectEvent event) {
        RegisteredServer target = event.getResult().getServer().orElse(null);
        if (target == null) {
            return;
        }
        Player player = event.getPlayer();
        String oldest =
                synchronizer.oldestClientVersion(target.getServerInfo().getName()).orElse("");
        if (allows(oldest, player.getProtocolVersion())) {
            return;
        }
        event.setResult(ServerPreConnectEvent.ServerResult.denied());
        Component message =
                Component.text("Bitte nutze Minecraft " + oldest + " oder neuer.", Branding.ORANGE);
        if (player.getCurrentServer().isPresent()) {
            player.sendMessage(message);
        } else {
            player.disconnect(message);
        }
    }

    static boolean allows(String oldest, ProtocolVersion client) {
        if (oldest.isEmpty()) {
            return true;
        }
        return Arrays.stream(ProtocolVersion.values())
                .filter(version -> version.getVersionsSupportedBy().contains(oldest))
                .findFirst()
                .map(version -> client.getProtocol() >= version.getProtocol())
                .orElse(true);
    }
}
