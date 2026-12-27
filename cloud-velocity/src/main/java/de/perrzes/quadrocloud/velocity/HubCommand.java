package de.perrzes.quadrocloud.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.proxy.Player;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

public final class HubCommand implements SimpleCommand {
    private final LobbySelector lobbies;

    @Inject
    HubCommand(LobbySelector lobbies) {
        this.lobbies = lobbies;
    }

    @Override
    public void execute(Invocation invocation) {
        if (!(invocation.source() instanceof Player player)) {
            return;
        }
        boolean inLobby =
                player.getCurrentServer()
                        .map(connection -> lobbies.isLobby(connection.getServerInfo().getName()))
                        .orElse(false);
        if (inLobby) {
            player.sendMessage(
                    Component.text("Du bist bereits in der Lobby.", NamedTextColor.GRAY));
            return;
        }
        lobbies.select(player.getUniqueId())
                .ifPresentOrElse(
                        lobby -> player.createConnectionRequest(lobby).fireAndForget(),
                        () ->
                                player.sendMessage(
                                        Component.text(
                                                "Zurzeit ist keine Lobby erreichbar.",
                                                NamedTextColor.RED)));
    }
}
