package de.perrzes.quadrocloud.node.prepare.configurator;

import de.perrzes.quadrocloud.node.prepare.PreparationContext;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.serialize.SerializationException;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

public class PaperConfigurator implements ServiceConfigurator {
    private static final Logger LOGGER = LoggerFactory.getLogger(PaperConfigurator.class);

    @Override
    public void configure(PreparationContext context) throws IOException {
        if (!context.assignment().eulaAccepted()) {
            throw new IOException(
                    "The Minecraft EULA is not accepted. Read https://aka.ms/MinecraftEULA and set"
                            + " 'eula: true' in cloud.yml.");
        }
        ServerProperties.write(context);
        Files.writeString(context.directory().resolve("eula.txt"), "eula=true\n");
        configurePaper(context);
        configureSpigot(context);
        Path plugins = context.directory().resolve("plugins");
        if (!BundledPlugin.GUARD.install(plugins)) {
            LOGGER.warn("{}: QuadroGuard is not part of this build", context.assignment().id());
        }
        Metrics.disable(plugins.resolve("bStats").resolve("config.yml"), "enabled: false\n");
    }

    @Override
    public Map<String, String> environment(PreparationContext context) {
        return DatabaseEnvironment.with(
                context.assignment(),
                Map.of("PAPER_VELOCITY_SECRET", context.assignment().forwardingSecret()));
    }

    protected void customize(PreparationContext context, ConfigurationNode paperGlobal)
            throws SerializationException {}

    private void configureSpigot(PreparationContext context) throws IOException {
        YamlConfigurationLoader loader = loader(context.directory().resolve("spigot.yml"));
        ConfigurationNode root = loader.load();
        root.node("settings", "bungeecord").set(false);
        root.node("settings", "restart-on-crash").set(false);
        loader.save(root);
    }

    private void configurePaper(PreparationContext context) throws IOException {
        Path file = context.directory().resolve("config").resolve("paper-global.yml");
        Files.createDirectories(file.getParent());
        YamlConfigurationLoader loader = loader(file);
        ConfigurationNode root = loader.load();
        ConfigurationNode velocity = root.node("proxies", "velocity");
        velocity.node("enabled").set(true);
        velocity.node("online-mode").set(context.assignment().proxyOnlineMode());
        velocity.node("secret").set(context.assignment().forwardingSecret());
        root.node("proxies", "proxy-protocol").set(false);
        if (context.crossplay()) {
            root.node("unsupported-settings", "perform-username-validation").set(false);
        }
        customize(context, root);
        loader.save(root);
        if (!loader.load().node("proxies", "velocity", "enabled").getBoolean(false)) {
            throw new IOException("Could not enable Velocity forwarding in " + file);
        }
    }

    private static YamlConfigurationLoader loader(Path file) {
        return YamlConfigurationLoader.builder()
                .path(file)
                .nodeStyle(NodeStyle.BLOCK)
                .indent(2)
                .build();
    }
}
