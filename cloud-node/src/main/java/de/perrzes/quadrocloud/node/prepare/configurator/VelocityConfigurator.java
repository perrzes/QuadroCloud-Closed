package de.perrzes.quadrocloud.node.prepare.configurator;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.electronwill.nightconfig.core.io.WritingMode;
import de.perrzes.quadrocloud.common.io.FileOperations;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import de.perrzes.quadrocloud.node.prepare.PreparationContext;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class VelocityConfigurator implements ServiceConfigurator {
    private static final Pattern INTEGER = Pattern.compile("-?\\d{1,9}");

    @Override
    public void configure(PreparationContext context) throws IOException {
        Path file = context.directory().resolve("velocity.toml");
        boolean generated = !Files.exists(file);
        if (generated) {
            extractDefaultConfiguration(context.jar(), file);
        }
        write(context, file, generated);

        Path secret = context.directory().resolve("forwarding.secret");
        Files.writeString(secret, context.assignment().forwardingSecret());
        FileOperations.restrictToOwner(secret);

        Path plugins = context.directory().resolve("plugins");
        if (!BundledPlugin.PROXY.install(plugins)) {
            throw new IOException("The proxy plugin is missing, build with 'gradlew build'");
        }
        Metrics.disable(plugins.resolve("bStats").resolve("config.txt"), "enabled=false\n");
    }

    @Override
    public Map<String, String> environment(PreparationContext context) {
        return DatabaseEnvironment.with(
                context.assignment(),
                Map.of(
                        "QUADRO_CONTROLLER", context.assignment().controllerUrl(),
                        "QUADRO_TOKEN", context.assignment().proxyToken()));
    }

    private static void write(PreparationContext context, Path file, boolean generated) {
        boolean linux = System.getProperty("os.name", "").startsWith("Linux");
        boolean behindEdge = context.assignment().behindEdge();
        try (CommentedFileConfig config =
                CommentedFileConfig.builder(file)
                        .preserveInsertionOrder()
                        .sync()
                        .writingMode(WritingMode.REPLACE)
                        .build()) {
            config.load();
            if (generated) {
                config.set("motd", context.resolvePlaceholders(context.group().proxy().motd()));
                config.set("show-max-players", context.group().maxPlayers());
                config.set("enable-player-address-logging", false);
                config.set("advanced.tcp-fast-open", linux);
                config.set("advanced.enable-reuse-port", linux);
                config.set("advanced.login-ratelimit", behindEdge ? 1000 : 3000);
                config.set("packet-limiter.packets-per-second", 500);
                config.set("servers", config.createSubConfig());
                config.set(List.of("servers", "try"), List.of());
                config.set("forced-hosts", config.createSubConfig());
            }
            context.group()
                    .properties()
                    .forEach((key, value) ->
                            config.set(key, typed(context.resolvePlaceholders(value))));

            config.set("bind", NetworkAddresses.format(context.listen()));
            config.set("online-mode", context.group().proxy().onlineMode());
            config.set("player-info-forwarding-mode", "modern");
            config.set("forwarding-secret-file", "forwarding.secret");
            config.set("advanced.haproxy-protocol", behindEdge);
            config.set("query.enabled", false);
            if (context.crossplay()) {
                config.set("force-key-authentication", false);
            }
            config.save();
        }
    }

    private static Object typed(String value) {
        if (value.equals("true") || value.equals("false")) {
            return Boolean.valueOf(value);
        }
        return INTEGER.matcher(value).matches() ? (Object) Integer.valueOf(value) : value;
    }

    private static void extractDefaultConfiguration(Path jar, Path target) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry("default-velocity.toml");
            if (entry == null) {
                throw new IOException("default-velocity.toml is missing in " + jar.getFileName());
            }
            try (InputStream in = zip.getInputStream(entry)) {
                Files.copy(in, target);
            }
        }
    }
}
