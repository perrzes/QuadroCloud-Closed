package de.perrzes.quadrocloud.launcher;

import com.sun.management.OperatingSystemMXBean;
import java.io.IOException;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

final class DefaultFiles {
    private DefaultFiles() {}

    static boolean createCluster(Path home) throws IOException {
        boolean firstRun = !Files.exists(home.resolve("cloud.yml"));
        if (firstRun) {
            copy("cloud.yml", home.resolve("cloud.yml"));
        }
        Path groups = home.resolve("groups");
        if (!Files.exists(groups)) {
            for (String group : List.of("proxy.yml", "lobby.yml", "survival.yml")) {
                copy("groups/" + group, groups.resolve(group));
            }
        }
        for (String template :
                List.of(
                        "global",
                        "global-proxy",
                        "global-server",
                        "global-proxy/plugins/Geyser-Velocity/packs",
                        "global-proxy/plugins/Geyser-Velocity/custom_mappings")) {
            Files.createDirectories(home.resolve("templates").resolve(template));
        }
        Files.createDirectories(home.resolve("packs"));
        return firstRun;
    }

    static boolean create(Path home, String name) throws IOException {
        if (Files.exists(home.resolve(name))) {
            return false;
        }
        copy(name, home.resolve(name));
        return true;
    }

    private static void copy(String resource, Path target) throws IOException {
        try (InputStream in = DefaultFiles.class.getResourceAsStream("/defaults/" + resource)) {
            if (in == null) {
                throw new IOException("Missing resource " + resource);
            }
            String content =
                    new String(in.readAllBytes(), StandardCharsets.UTF_8)
                            .replace("%maxMemory%", String.valueOf(suggestedMemory()));
            Files.createDirectories(target.toAbsolutePath().getParent());
            Files.writeString(target, content);
        }
    }

    private static long suggestedMemory() {
        OperatingSystemMXBean system =
                (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        return Math.max(2048, system.getTotalMemorySize() / (1024 * 1024) - 3072);
    }
}
