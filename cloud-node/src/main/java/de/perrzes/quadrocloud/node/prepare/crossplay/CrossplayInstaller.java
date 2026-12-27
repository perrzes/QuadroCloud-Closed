package de.perrzes.quadrocloud.node.prepare.crossplay;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.api.cluster.BedrockSetup;
import de.perrzes.quadrocloud.api.cluster.ServiceAssignment;
import de.perrzes.quadrocloud.common.inject.HomeDirectory;
import de.perrzes.quadrocloud.common.io.FileOperations;
import de.perrzes.quadrocloud.node.NodeSettings;
import de.perrzes.quadrocloud.node.prepare.ManagedPlugins;
import de.perrzes.quadrocloud.node.prepare.PreparationContext;
import de.perrzes.quadrocloud.node.software.PluginRepository.Plugin;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

@Singleton
public final class CrossplayInstaller {
    private static final Logger LOGGER = LoggerFactory.getLogger(CrossplayInstaller.class);
    private static final String GEYSER_FOLDER = "Geyser-Velocity";

    private final ManagedPlugins managedPlugins;
    private final NodeSettings node;
    private final Path persisted;

    @Inject
    CrossplayInstaller(ManagedPlugins managedPlugins, NodeSettings node, @HomeDirectory Path home) {
        this.managedPlugins = managedPlugins;
        this.node = node;
        this.persisted = home.resolve("data").resolve("persist");
    }

    public void restore(ServiceAssignment assignment, Path directory) throws IOException {
        if (keepsState(assignment)) {
            FileOperations.copyTree(persisted.resolve(assignment.id()), directory, path -> true);
        }
    }

    public void save(ServiceAssignment assignment, Path directory) {
        Path data = directory.resolve("plugins").resolve(GEYSER_FOLDER);
        if (!keepsState(assignment) || !Files.isDirectory(data)) {
            return;
        }
        Path target = persisted.resolve(assignment.id()).resolve("plugins").resolve(GEYSER_FOLDER);
        try {
            FileOperations.copyTree(data, target, path -> !path.toString().equals("config.yml"));
        } catch (IOException e) {
            LOGGER.warn("{}: cannot keep the Geyser data: {}", assignment.id(), e.getMessage());
        }
    }

    public boolean install(PreparationContext context) throws IOException, InterruptedException {
        Path plugins = context.directory().resolve("plugins");
        Path data = plugins.resolve(GEYSER_FOLDER);
        try {
            managedPlugins.provide(plugins, "geyser", Plugin.GEYSER);
            managedPlugins.provide(plugins, "floodgate", Plugin.FLOODGATE);
        } catch (IOException e) {
            LOGGER.warn(
                    "{}: Bedrock is unavailable: {}", context.assignment().id(), e.getMessage());
            return false;
        }
        if (context.group().proxy().consoles()) {
            try {
                managedPlugins.provide(
                        data.resolve("extensions"), "xbox", Plugin.CONSOLES_EXTENSION);
            } catch (IOException e) {
                LOGGER.warn(
                        "{}: console friend joins are unavailable: {}",
                        context.assignment().id(),
                        e.getMessage());
            }
        }
        writeIdentity(context.assignment().bedrock(), data);
        writeConfiguration(context, data.resolve("config.yml"));
        return true;
    }

    private static boolean keepsState(ServiceAssignment assignment) {
        return assignment.group().isProxy()
                && !assignment.group().persistent()
                && assignment.bedrock().enabled();
    }

    private static void writeIdentity(BedrockSetup bedrock, Path data) throws IOException {
        if (bedrock.identity().isEmpty()) {
            return;
        }
        Path file = data.resolve("nethernet").resolve("identity.pem");
        FileOperations.writeAtomic(file, bedrock.identity());
        FileOperations.restrictToOwner(file);
    }

    private void writeConfiguration(PreparationContext context, Path file) throws IOException {
        Files.createDirectories(file.getParent());
        YamlConfigurationLoader loader =
                YamlConfigurationLoader.builder()
                        .path(file)
                        .nodeStyle(NodeStyle.BLOCK)
                        .indent(2)
                        .build();
        ConfigurationNode root = loader.load();
        boolean behindEdge = context.assignment().behindEdge();
        List<String> relays = behindEdge ? relays(context) : List.of();
        List<String> advertise = context.assignment().bedrock().advertise();

        if (root.node("config-version").virtual()) {
            root.node("config-version").set(12);
        }
        ConfigurationNode bedrock = root.node("bedrock");
        bedrock.node("address").set(context.bedrockListen().getHostString());
        bedrock.node("port").set(context.bedrockListen().getPort());
        bedrock.node("webrtc-port").set(0);
        bedrock.node("clone-remote-port").set(false);
        bedrock.node("signaling", "mode").set("builtin");
        if (!advertise.isEmpty()) {
            bedrock.node("signaling", "advertise-addresses").setList(String.class, advertise);
            bedrock.node("signaling", "stun-discovery").set(false);
        }
        root.node("java", "auth-type").set("floodgate");
        if (root.node("motd", "primary-motd").virtual()) {
            root.node("motd", "passthrough-motd").set(false);
            root.node("motd", "primary-motd").set(plain(context.group().proxy().motd()));
            root.node("motd", "secondary-motd").set("QuadroCloud");
            root.node("gameplay", "server-name").set("QuadroCloud");
        }
        ConfigurationNode advanced = root.node("advanced");
        advanced.node("java", "use-haproxy-protocol").set(behindEdge);
        advanced.node("bedrock", "haproxy-protocol-whitelisted-ips").setList(String.class, relays);
        advanced.node("bedrock", "webrtc-proxy-protocol-relays").setList(String.class, relays);
        root.node("enable-metrics").set(false);
        loader.save(root);
    }

    private static String plain(String motd) {
        return motd.replaceAll("<[^<>]*>|[&§][0-9a-fk-orA-FK-OR]", "").strip();
    }

    private List<String> relays(PreparationContext context) {
        Set<String> relays = new LinkedHashSet<>(List.of("127.0.0.1", "::1"));
        InetAddress bind = context.bedrockListen().getAddress();
        if (!bind.isAnyLocalAddress()) {
            relays.add(bind.getHostAddress());
        }
        relays.addAll(node.relays());
        return List.copyOf(relays);
    }
}
