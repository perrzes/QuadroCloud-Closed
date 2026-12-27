package de.perrzes.quadrocloud.node.prepare.configurator;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

enum BundledPlugin {
    PROXY("quadrocloud-velocity.jar"),
    GUARD("quadrocloud-guard.jar");

    private final String file;

    BundledPlugin(String file) {
        this.file = file;
    }

    boolean install(Path plugins) throws IOException {
        try (InputStream in = BundledPlugin.class.getResourceAsStream("/plugins/" + file)) {
            if (in == null) {
                return false;
            }
            Files.createDirectories(plugins);
            Files.copy(in, plugins.resolve(file), StandardCopyOption.REPLACE_EXISTING);
            return true;
        }
    }
}
