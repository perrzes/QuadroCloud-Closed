package de.perrzes.quadrocloud.shield.edge;

import de.perrzes.quadrocloud.common.io.FileOperations;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LocalPackSource implements PackSource {
    private static final Logger LOGGER = LoggerFactory.getLogger(LocalPackSource.class);

    private record Hashed(long size, long modified, String sha1) {}

    private final Path file;
    private Hashed hashed;

    public LocalPackSource(Path file) {
        this.file = file;
    }

    public Path path() {
        return file;
    }

    public synchronized Optional<String> sha1() {
        try {
            if (!Files.isRegularFile(file)) {
                return Optional.empty();
            }
            long size = Files.size(file);
            long modified = Files.getLastModifiedTime(file).toMillis();
            if (hashed == null || hashed.size() != size || hashed.modified() != modified) {
                hashed = new Hashed(size, modified, FileOperations.hash(file, "SHA-1"));
            }
            return Optional.of(hashed.sha1());
        } catch (IOException e) {
            LOGGER.warn("Cannot read {}: {}", file, e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public Optional<Path> file(String sha1) {
        return sha1().filter(sha1::equals).map(ignored -> file);
    }
}
