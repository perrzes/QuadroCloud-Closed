package de.perrzes.quadrocloud.node.prepare.configurator;

import de.perrzes.quadrocloud.node.prepare.PreparationContext;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

final class ServerProperties {
    private ServerProperties() {}

    static void write(PreparationContext context) throws IOException {
        Path file = context.directory().resolve("server.properties");
        Properties properties = new Properties();
        if (Files.exists(file)) {
            try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                properties.load(reader);
            }
        }
        properties.putIfAbsent("view-distance", "8");
        properties.putIfAbsent("simulation-distance", "6");
        properties.putIfAbsent("white-list", "false");
        context.group()
                .properties()
                .forEach((key, value) ->
                        properties.setProperty(key, context.resolvePlaceholders(value)));
        enforce(context, properties);
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            properties.store(writer, "Managed by QuadroCloud");
        }
    }

    private static void enforce(PreparationContext context, Properties properties) {
        boolean local = context.listen().getAddress().isLoopbackAddress();
        properties.setProperty("server-ip", context.listen().getHostString());
        properties.setProperty("server-port", String.valueOf(context.listen().getPort()));
        properties.setProperty("max-players", String.valueOf(context.group().maxPlayers()));
        boolean paperBased = context.group().software().isPaperBased();
        properties.setProperty("online-mode", "false");
        properties.setProperty("enable-status", String.valueOf(!paperBased));
        properties.setProperty("hide-online-players", "true");
        properties.setProperty("log-ips", "false");
        if (context.crossplay() || !context.group().minClientVersion().isEmpty()) {
            properties.setProperty("enforce-secure-profile", "false");
        }
        if (!context.group().persistent()) {
            properties.putIfAbsent("sync-chunk-writes", "false");
        }
        properties.setProperty("enable-rcon", "false");
        properties.setProperty("rcon.password", "");
        properties.setProperty("enable-query", "false");
        properties.setProperty("management-server-enabled", "false");
        properties.setProperty("prevent-proxy-connections", "false");
        properties.setProperty("accepts-transfers", "false");
        properties.setProperty("network-compression-threshold", local ? "-1" : "256");
    }
}
