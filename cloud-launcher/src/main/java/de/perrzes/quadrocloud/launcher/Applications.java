package de.perrzes.quadrocloud.launcher;

import com.google.gson.Gson;
import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import com.google.inject.Injector;
import com.google.inject.Module;
import com.google.inject.multibindings.Multibinder;
import com.google.inject.multibindings.OptionalBinder;
import de.perrzes.quadrocloud.api.cluster.ControllerLink;
import de.perrzes.quadrocloud.common.config.YamlLoader;
import de.perrzes.quadrocloud.common.console.ConsoleCommand;
import de.perrzes.quadrocloud.common.console.Theme;
import de.perrzes.quadrocloud.common.inject.CommonModule;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import de.perrzes.quadrocloud.controller.ControllerModule;
import de.perrzes.quadrocloud.controller.api.ApiServer;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;
import de.perrzes.quadrocloud.controller.cluster.ClusterSettings;
import de.perrzes.quadrocloud.controller.console.ShutdownCommand;
import de.perrzes.quadrocloud.controller.database.DocumentDatabase;
import de.perrzes.quadrocloud.controller.group.GroupRegistry;
import de.perrzes.quadrocloud.node.NodeAgent;
import de.perrzes.quadrocloud.node.NodeModule;
import de.perrzes.quadrocloud.node.NodeSettings;
import de.perrzes.quadrocloud.node.link.HttpControllerLink;
import de.perrzes.quadrocloud.node.link.RemoteControllerSettings;
import de.perrzes.quadrocloud.shield.ShieldModule;
import de.perrzes.quadrocloud.shield.edge.EdgeServer;
import de.perrzes.quadrocloud.shield.edge.LocalPackSource;
import de.perrzes.quadrocloud.shield.edge.PackSource;
import de.perrzes.quadrocloud.shield.edge.UpstreamSource;
import de.perrzes.quadrocloud.shield.settings.EdgeMode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class Applications {
    private static final Logger LOGGER = LoggerFactory.getLogger(Applications.class);

    private final Path home;

    Applications(Path home) {
        this.home = home;
    }

    CloudSettings cloudSettings() throws IOException {
        return load("cloud.yml", CloudSettings.defaults(), CloudSettings.class);
    }

    void cluster() throws IOException {
        if (DefaultFiles.createCluster(home)) {
            LOGGER.info("Created cloud.yml and groups/ in {}", home);
            LOGGER.info(
                    "By running the cloud you accept the Minecraft EULA (eula: true in cloud.yml):"
                            + " https://aka.ms/MinecraftEULA");
        }
        CloudSettings settings = cloudSettings();
        InstanceLock.acquire(home);
        boolean localNode = settings.node().maxMemory() > 0;
        EdgeMode edgeMode = settings.edge().mode();
        if (localNode) {
            requirePrivate(settings.node());
        }
        if (!settings.eula()) {
            LOGGER.warn("eula is false in cloud.yml, Minecraft servers will not start");
        }
        if (edgeMode == EdgeMode.OFF) {
            LOGGER.warn("The edge is off: proxies are public and unprotected");
        }

        List<Module> modules = new ArrayList<>();
        modules.add(new CommonModule(home));
        Theme theme = new Theme(settings.console().color());
        modules.add(binder -> binder.bind(Theme.class).toInstance(theme));
        int bedrockPort =
                settings.edge().bedrock().enabled()
                        ? NetworkAddresses.parse(settings.edge().bedrock().bind(), 19132).getPort()
                        : 0;
        modules.add(
                new ControllerModule(
                        settings.controller(),
                        new ClusterSettings(
                                edgeMode != EdgeMode.OFF,
                                settings.eula(),
                                localNode ? settings.node().name() : "",
                                bedrockPort,
                                publicAddress(settings),
                                edgeMode == EdgeMode.OFF
                                        ? 0
                                        : NetworkAddresses.parse(settings.edge().bind(), 25565)
                                                .getPort())));
        if (localNode) {
            modules.add(new NodeModule(settings.node(), settings.download()));
        }
        if (edgeMode == EdgeMode.EMBEDDED) {
            modules.add(new ShieldModule(settings.shield(), settings.edge()));
        }
        Injector injector = Guice.createInjector(modules);

        ClusterController cluster = injector.getInstance(ClusterController.class);
        ApiServer api = injector.getInstance(ApiServer.class);
        NodeAgent agent = localNode ? injector.getInstance(NodeAgent.class) : null;
        EdgeServer edge =
                edgeMode == EdgeMode.EMBEDDED ? injector.getInstance(EdgeServer.class) : null;
        GroupRegistry groups = injector.getInstance(GroupRegistry.class);

        Lifecycle.run(
                injector,
                () -> {
                    start(groups::load);
                    start(api::start);
                    cluster.start();
                    if (edge != null) {
                        start(edge::start);
                    }
                    if (agent != null) {
                        agent.start();
                    }
                    LOGGER.info("Cloud is running, type 'help' for commands");
                },
                () -> {
                    cluster.shutdown();
                    if (agent != null) {
                        agent.stop();
                    }
                    if (edge != null) {
                        edge.stop();
                    }
                    api.stop();
                    injector.getInstance(DocumentDatabase.class).close();
                });
    }

    private static String publicAddress(CloudSettings settings) {
        if (!settings.edge().publicAddress().isEmpty()) {
            return settings.edge().publicAddress();
        }
        String detected =
                NetworkAddresses.detectOwn().map(InetAddress::getHostAddress).orElse("127.0.0.1");
        LOGGER.warn(
                "edge.publicAddress is empty, using {}. Set it to your public IP or domain, Bedrock"
                        + " players and resource packs need it.",
                detected);
        return detected;
    }

    void node() throws IOException {
        if (DefaultFiles.create(home, "node.yml")) {
            LOGGER.info("Created node.yml, enter the controller address and node token");
            return;
        }
        RemoteNodeSettings settings =
                load("node.yml", RemoteNodeSettings.defaults(), RemoteNodeSettings.class);
        requirePrivate(settings.node());
        InstanceLock.acquire(home);
        Injector injector =
                Guice.createInjector(
                        new CommonModule(home),
                        new NodeModule(settings.node(), settings.download()),
                        new AbstractModule() {
                            @Override
                            protected void configure() {
                                bind(RemoteControllerSettings.class)
                                        .toInstance(
                                                new RemoteControllerSettings(
                                                        settings.controller(), settings.token()));
                                bind(ControllerLink.class).to(HttpControllerLink.class);
                                Multibinder.newSetBinder(binder(), ConsoleCommand.class)
                                        .addBinding()
                                        .to(ShutdownCommand.class);
                            }
                        });
        NodeAgent agent = injector.getInstance(NodeAgent.class);
        Lifecycle.run(injector, agent::start, agent::stop);
    }

    void edge() throws IOException {
        if (DefaultFiles.create(home, "edge.yml")) {
            LOGGER.info("Created edge.yml, enter the upstream proxies");
            return;
        }
        RemoteEdgeSettings settings =
                load("edge.yml", RemoteEdgeSettings.defaults(), RemoteEdgeSettings.class);
        InstanceLock.acquire(home);
        List<InetSocketAddress> fixed =
                settings.edge().upstreams().stream()
                        .map(address -> NetworkAddresses.parse(address, 25577))
                        .toList();
        if (fixed.isEmpty() && settings.controller().isBlank()) {
            throw new IOException("edge.yml needs edge.upstreams or a controller");
        }
        Injector injector =
                Guice.createInjector(
                        new CommonModule(home),
                        new ShieldModule(settings.shield(), settings.edge()),
                        new AbstractModule() {
                            @Override
                            protected void configure() {
                                UpstreamSource source =
                                        fixed.isEmpty()
                                                ? new HttpUpstreamSource(
                                                        settings.controller(),
                                                        settings.token(),
                                                        new Gson())
                                                : () -> fixed;
                                bind(UpstreamSource.class).toInstance(source);
                                PackSource packs =
                                        settings.controller().isBlank()
                                                ? new LocalPackSource(
                                                        home.resolve("packs").resolve("java.zip"))
                                                : new RemotePackSource(
                                                        settings.controller(),
                                                        settings.token(),
                                                        home.resolve("cache"));
                                OptionalBinder.newOptionalBinder(binder(), PackSource.class)
                                        .setBinding()
                                        .toInstance(packs);
                                Multibinder.newSetBinder(binder(), ConsoleCommand.class)
                                        .addBinding()
                                        .to(ShutdownCommand.class);
                            }
                        });
        EdgeServer edge = injector.getInstance(EdgeServer.class);
        Lifecycle.run(injector, () -> start(edge::start), edge::stop);
    }

    private <T> T load(String name, T defaults, Class<T> type) throws IOException {
        Injector injector = Guice.createInjector(new CommonModule(home));
        return injector.getInstance(YamlLoader.class).load(home.resolve(name), defaults, type);
    }

    private static void requirePrivate(NodeSettings node) {
        NetworkAddresses.requirePrivate("node.address", new InetSocketAddress(node.address(), 0));
        NetworkAddresses.requirePrivate(
                "node.proxyAddress", new InetSocketAddress(node.proxyBindAddress(), 0));
    }

    @FunctionalInterface
    private interface Startup {
        void run() throws IOException;
    }

    private static void start(Startup startup) {
        try {
            startup.run();
        } catch (IOException e) {
            throw new UncheckedIOException(e.getMessage(), e);
        }
    }
}
