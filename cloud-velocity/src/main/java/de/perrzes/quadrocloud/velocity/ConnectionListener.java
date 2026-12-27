package de.perrzes.quadrocloud.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.event.ResultedEvent;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.event.player.KickedFromServerEvent;
import com.velocitypowered.api.event.player.PlayerChooseInitialServerEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

public final class ConnectionListener {
    private final LobbySelector lobbies;
    private final ServerSynchronizer synchronizer;
    private final PackOffers packs;

    @Inject
    ConnectionListener(LobbySelector lobbies, ServerSynchronizer synchronizer, PackOffers packs) {
        this.synchronizer = synchronizer;
        this.lobbies = lobbies;
        this.packs = packs;
    }

    @Subscribe
    public void onConnected(ServerPostConnectEvent event) {
        if (event.getPreviousServer() == null) {
            packs.offer(event.getPlayer());
        }
    }

    @Subscribe
    public void onLogin(LoginEvent event) {
        if (synchronizer.maintenance()
                && !event.getPlayer().hasPermission("quadrocloud.maintenance")) {
            event.setResult(
                    ResultedEvent.ComponentResult.denied(
                            Component.text("QuadroCloud ist gerade in Wartung.", Branding.ORANGE)));
        }
    }

    @Subscribe
    public void onInitialServer(PlayerChooseInitialServerEvent event) {
        lobbies.select(event.getPlayer().getUniqueId()).ifPresent(event::setInitialServer);
    }

    @Subscribe
    public void onKick(KickedFromServerEvent event) {
        if (event.kickedDuringServerConnect()) {
            return;
        }
        String from = event.getServer().getServerInfo().getName();
        lobbies.avoid(event.getPlayer().getUniqueId(), from);
        Component reason =
                event.getServerKickReason()
                        .orElse(Component.text("Der Server wurde beendet.", NamedTextColor.GRAY));
        lobbies.select(event.getPlayer().getUniqueId())
                .ifPresent(lobby ->
                        event.setResult(
                                KickedFromServerEvent.RedirectPlayer.create(lobby, reason)));
    }

    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        lobbies.forget(event.getPlayer().getUniqueId());
    }
}
