package de.perrzes.quadrocloud.shield.edge;

import java.nio.file.Path;
import java.util.Optional;

@FunctionalInterface
public interface PackSource {
    Optional<Path> file(String sha1);
}
