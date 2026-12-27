package de.perrzes.quadrocloud.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.command.SimpleCommand;
import de.perrzes.quadrocloud.api.proxy.BackendServer;
import java.util.Comparator;
import net.kyori.adventure.text.Component;

public final class CloudCommand implements SimpleCommand {
    private final ServerSynchronizer synchronizer;

    @Inject
    CloudCommand(ServerSynchronizer synchronizer) {
        this.synchronizer = synchronizer;
    }

    @Override
    public void execute(Invocation invocation) {
        synchronizer.servers().stream()
                .sorted(Comparator.comparing(BackendServer::name))
                .forEach(server ->
                        invocation
                                .source()
                                .sendMessage(
                                        Component.text(
                                                server.name()
                                                        + "  "
                                                        + server.players()
                                                        + "/"
                                                        + server.maxPlayers(),
                                                Branding.ORANGE)));
    }

    @Override
    public boolean hasPermission(Invocation invocation) {
        return invocation.source().hasPermission("quadrocloud.admin");
    }
}
