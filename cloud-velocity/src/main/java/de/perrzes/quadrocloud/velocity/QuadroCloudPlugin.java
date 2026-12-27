package de.perrzes.quadrocloud.velocity;

import com.google.inject.AbstractModule;
import com.google.inject.Inject;
import com.google.inject.Injector;
import com.velocitypowered.api.command.CommandManager;
import com.velocitypowered.api.command.SimpleCommand;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.proxy.ProxyServer;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;

@Plugin(id = "quadrocloud", name = "QuadroCloud", version = "1.0.0")
public final class QuadroCloudPlugin {
    private final ProxyServer proxy;
    private final Injector injector;
    private final Logger logger;

    @Inject
    QuadroCloudPlugin(ProxyServer proxy, Injector injector, Logger logger) {
        this.proxy = proxy;
        this.injector = injector;
        this.logger = logger;
    }

    @Subscribe
    public void onInitialize(ProxyInitializeEvent event) {
        Optional<CloudEnvironment> environment = CloudEnvironment.read();
        if (environment.isEmpty()) {
            logger.warn("This proxy was not started by the QuadroCloud, the plugin stays inactive");
            return;
        }
        Injector cloud =
                injector.createChildInjector(
                        new AbstractModule() {
                            @Override
                            protected void configure() {
                                bind(CloudEnvironment.class).toInstance(environment.get());
                            }
                        });
        cloud.getInstance(ParentWatch.class).start();
        proxy.getEventManager().register(this, cloud.getInstance(ConnectionListener.class));
        proxy.getEventManager().register(this, cloud.getInstance(VersionGate.class));
        register("hub", cloud.getInstance(HubCommand.class), "lobby", "l");
        register("cloud", cloud.getInstance(CloudCommand.class));
        proxy.getScheduler()
                .buildTask(this, cloud.getInstance(ServerSynchronizer.class))
                .repeat(1, TimeUnit.SECONDS)
                .schedule();
    }

    private void register(String name, SimpleCommand command, String... aliases) {
        CommandManager commands = proxy.getCommandManager();
        commands.register(
                commands.metaBuilder(name).aliases(aliases).plugin(this).build(), command);
    }
}
