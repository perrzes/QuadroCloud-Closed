package de.perrzes.quadrocloud.controller;

import com.google.inject.AbstractModule;
import com.google.inject.Provides;
import com.google.inject.Singleton;
import com.google.inject.multibindings.OptionalBinder;
import de.perrzes.quadrocloud.api.cluster.ControllerLink;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;
import de.perrzes.quadrocloud.controller.cluster.ClusterSettings;
import de.perrzes.quadrocloud.controller.cluster.LocalControllerLink;
import de.perrzes.quadrocloud.controller.console.ControllerCommandModule;
import de.perrzes.quadrocloud.controller.pack.ResourcePacks;
import de.perrzes.quadrocloud.shield.edge.PackSource;
import de.perrzes.quadrocloud.shield.edge.UpstreamSource;
import java.net.InetSocketAddress;
import java.util.List;

public final class ControllerModule extends AbstractModule {
    private final ControllerSettings controllerSettings;
    private final ClusterSettings clusterSettings;

    public ControllerModule(
            ControllerSettings controllerSettings, ClusterSettings clusterSettings) {
        this.controllerSettings = controllerSettings;
        this.clusterSettings = clusterSettings;
    }

    @Override
    protected void configure() {
        bind(ControllerSettings.class).toInstance(controllerSettings);
        bind(ClusterSettings.class).toInstance(clusterSettings);
        bind(ControllerLink.class).to(LocalControllerLink.class);
        OptionalBinder.newOptionalBinder(binder(), PackSource.class)
                .setBinding()
                .to(ResourcePacks.class);
        install(new ControllerCommandModule());
    }

    @Provides
    @Singleton
    UpstreamSource upstreamSource(ClusterController cluster) {
        return new UpstreamSource() {
            @Override
            public List<InetSocketAddress> upstreams() {
                return cluster.upstreams();
            }

            @Override
            public List<InetSocketAddress> bedrockUpstreams() {
                return cluster.bedrockUpstreams();
            }
        };
    }
}
