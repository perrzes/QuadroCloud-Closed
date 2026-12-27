package de.perrzes.quadrocloud.controller.console;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.common.inject.HomeDirectory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.spongepowered.configurate.CommentedConfigurationNode;
import org.spongepowered.configurate.yaml.NodeStyle;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

final class GroupFiles {
    private final Path directory;

    @Inject
    GroupFiles(@HomeDirectory Path home) {
        this.directory = home.resolve("groups");
    }

    boolean exists(String group) {
        return Files.exists(file(group));
    }

    void update(String group, Map<String, Object> values) throws IOException {
        YamlConfigurationLoader loader =
                YamlConfigurationLoader.builder()
                        .path(file(group))
                        .nodeStyle(NodeStyle.BLOCK)
                        .indent(2)
                        .build();
        Files.createDirectories(directory);
        CommentedConfigurationNode root = loader.load();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            root.node((Object[]) entry.getKey().split("\\.")).set(entry.getValue());
        }
        loader.save(root);
    }

    private Path file(String group) {
        if (!group.matches("[A-Za-z0-9_-]{1,32}")) {
            throw new IllegalArgumentException("Invalid group name: " + group);
        }
        return directory.resolve(group + ".yml");
    }
}
