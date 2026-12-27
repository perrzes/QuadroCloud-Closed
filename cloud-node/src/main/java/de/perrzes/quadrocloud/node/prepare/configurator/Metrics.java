package de.perrzes.quadrocloud.node.prepare.configurator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class Metrics {
    private Metrics() {}

    static void disable(Path configuration, String content) throws IOException {
        if (!Files.exists(configuration)) {
            Files.createDirectories(configuration.getParent());
            Files.writeString(configuration, content);
        }
    }
}
