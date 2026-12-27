package de.perrzes.quadrocloud.controller.group;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.api.group.GroupDefinition;
import de.perrzes.quadrocloud.api.software.SoftwareType;
import de.perrzes.quadrocloud.common.config.YamlLoader;
import de.perrzes.quadrocloud.common.inject.HomeDirectory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

@Singleton
public final class GroupRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger(GroupRegistry.class);
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]{1,32}");
    private static final Pattern VERSION = Pattern.compile("[A-Za-z0-9._-]{1,32}");
    private static final Pattern JAR = Pattern.compile("[A-Za-z0-9._-]+\\.jar");
    private static final Pattern CLIENT_VERSION =
            Pattern.compile("(1\\.(1[3-9]|2[0-9])|[2-9][0-9]\\.[0-9]{1,2})(\\.[0-9]{1,2})?");
    private static final Set<String> RESERVED = Set.of("global", "global-proxy", "global-server");

    private final Path directory;
    private final YamlLoader loader;
    private volatile Map<String, GroupDefinition> groups = Map.of();

    @Inject
    GroupRegistry(@HomeDirectory Path home, YamlLoader loader) {
        this.directory = home.resolve("groups");
        this.loader = loader;
    }

    public synchronized void load() throws IOException {
        List<GroupDefinition> loaded = new ArrayList<>();
        for (Path file : files()) {
            String name = file.getFileName().toString().replaceFirst("\\.ya?ml$", "");
            try {
                loaded.add(read(name, file));
            } catch (IOException | IllegalArgumentException e) {
                LOGGER.error("Group file {} is invalid: {}", file.getFileName(), e.getMessage());
                find(name).ifPresent(loaded::add);
            }
        }
        loaded.sort(
                Comparator.comparingInt(GroupDefinition::priority)
                        .thenComparing(GroupDefinition::name));
        Map<String, GroupDefinition> result = new LinkedHashMap<>();
        loaded.forEach(group -> result.put(group.name(), group));
        groups = result;
        LOGGER.info("Loaded {} group(s)", result.size());
    }

    public static boolean isClientVersion(String version) {
        return CLIENT_VERSION.matcher(version).matches();
    }

    public Optional<GroupDefinition> find(String name) {
        return Optional.ofNullable(groups.get(name));
    }

    public List<GroupDefinition> all() {
        return List.copyOf(groups.values());
    }

    private List<Path> files() throws IOException {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.filter(file -> file.getFileName().toString().matches(".+\\.ya?ml"))
                    .sorted()
                    .toList();
        }
    }

    private GroupDefinition read(String name, Path file) throws IOException {
        require(NAME.matcher(name).matches(), "invalid group name " + name);
        require(!RESERVED.contains(name), name + " is reserved for templates");
        String software =
                YamlConfigurationLoader.builder()
                        .path(file)
                        .build()
                        .load()
                        .node("software")
                        .getString();
        require(software != null, "'software' is missing");
        SoftwareType type = SoftwareType.valueOf(software.strip().toUpperCase(Locale.ROOT));
        GroupDefinition group =
                loader.load(file, GroupDefinition.defaults(name, type), GroupDefinition.class);
        validate(name, group);
        return group;
    }

    private static void validate(String name, GroupDefinition group) {
        require(name.equals(group.name()), "remove 'name', the file name is used");
        require(group.memory() >= 128, "memory must be at least 128");
        require(group.maxPlayers() >= 1, "maxPlayers must be at least 1");
        require(group.scaling().min() >= 0, "scaling.min must not be negative");
        require(group.scaling().max() >= group.scaling().min(), "scaling.max is below scaling.min");
        require(
                group.scaling().spare() >= 0 && group.scaling().spare() <= group.scaling().max(),
                "scaling.spare must be between 0 and scaling.max");
        require(
                group.scaling().startAtPercent() >= 1 && group.scaling().startAtPercent() <= 100,
                "scaling.startAtPercent must be between 1 and 100");
        require(group.scaling().stopIdleSeconds() >= 0, "scaling.stopIdleSeconds is negative");
        require(group.jvm().profile() != null, "jvm.profile is missing");
        require(group.proxy().port() >= 0 && group.proxy().port() <= 65_535, "invalid proxy.port");
        require(VERSION.matcher(group.version()).matches(), "invalid version");
        require(
                group.minClientVersion().isEmpty() || isClientVersion(group.minClientVersion()),
                "minClientVersion must be a Minecraft version from 1.13 on, like \"1.19.4\"");
        require(
                group.build().isEmpty() || VERSION.matcher(group.build()).matches(),
                "invalid build");
        require(JAR.matcher(group.jar()).matches(), "jar must be a plain .jar file name");
        require(
                group.templates().stream().allMatch(value -> NAME.matcher(value).matches()),
                "invalid template name");
        require(group.node().isEmpty() || NAME.matcher(group.node()).matches(), "invalid node");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
