package de.perrzes.quadrocloud.node.prepare.compat;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.node.prepare.ManagedPlugins;
import de.perrzes.quadrocloud.node.prepare.PreparationContext;
import de.perrzes.quadrocloud.node.software.PluginRepository.Plugin;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

@Singleton
public final class ViaInstaller {
    private static final Logger LOGGER = LoggerFactory.getLogger(ViaInstaller.class);

    private final ManagedPlugins managedPlugins;

    @Inject
    ViaInstaller(ManagedPlugins managedPlugins) {
        this.managedPlugins = managedPlugins;
    }

    public void install(PreparationContext context) throws IOException, InterruptedException {
        if (context.group().isProxy()) {
            return;
        }
        Path plugins = context.directory().resolve("plugins");
        String oldest = context.group().minClientVersion();
        if (oldest.isEmpty()) {
            managedPlugins.withdraw(plugins, "viaversion");
            managedPlugins.withdraw(plugins, "viabackwards");
            return;
        }
        try {
            managedPlugins.provide(plugins, "viaversion", Plugin.VIA_VERSION);
            managedPlugins.provide(plugins, "viabackwards", Plugin.VIA_BACKWARDS);
        } catch (IOException e) {
            LOGGER.warn(
                    "{}: only clients matching the server version can join: {}",
                    context.assignment().id(),
                    e.getMessage());
            return;
        }
        disableUpdateCheck(plugins.resolve("ViaVersion").resolve("config.yml"));
    }

    private static void disableUpdateCheck(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        YamlConfigurationLoader loader =
                YamlConfigurationLoader.builder()
                        .path(file)
                        .nodeStyle(NodeStyle.BLOCK)
                        .indent(2)
                        .build();
        ConfigurationNode root = loader.load();
        root.node("check-for-updates").set(false);
        loader.save(root);
    }
}
