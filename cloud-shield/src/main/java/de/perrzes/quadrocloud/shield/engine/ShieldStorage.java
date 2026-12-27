package de.perrzes.quadrocloud.shield.engine;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.common.inject.HomeDirectory;
import de.perrzes.quadrocloud.common.io.FileOperations;
import de.perrzes.quadrocloud.common.net.CidrSet;
import java.io.IOException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public final class ShieldStorage {
    private static final Logger LOGGER = LoggerFactory.getLogger(ShieldStorage.class);
    private static final String BLOCK_LIST = "blocklist.txt";

    private final Path data;
    private final Clock clock;

    @Inject
    public ShieldStorage(@HomeDirectory Path home, Clock clock) {
        this.data = home.resolve("data");
        this.clock = clock;
    }

    Map<IpKey, Long> load(String fileName) {
        Map<IpKey, Long> entries = new HashMap<>();
        Path file = data.resolve(fileName);
        if (!Files.exists(file)) {
            return entries;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String[] parts = line.split(" ");
                if (parts.length == 2 && Long.parseLong(parts[1]) > clock.millis()) {
                    entries.put(IpKey.parse(parts[0]), Long.parseLong(parts[1]));
                }
            }
        } catch (NumberFormatException | UnknownHostException e) {
            LOGGER.warn("Ignoring corrupt entry in {}", fileName);
        } catch (IOException e) {
            LOGGER.warn("Cannot read {}: {}", fileName, e.getMessage());
        }
        return entries;
    }

    synchronized void save(String fileName, Map<IpKey, Long> entries) {
        StringBuilder content = new StringBuilder();
        entries.forEach((key, until) -> content.append(key).append(' ').append(until).append('\n'));
        try {
            FileOperations.writeAtomic(data.resolve(fileName), content.toString());
        } catch (IOException e) {
            LOGGER.warn("Cannot write {}: {}", fileName, e.getMessage());
        }
    }

    void loadBlockList(CidrSet target) {
        try {
            int invalid = target.load(data.resolve(BLOCK_LIST));
            if (invalid > 0) {
                LOGGER.warn("{}: ignored {} invalid lines", BLOCK_LIST, invalid);
            }
        } catch (IOException e) {
            LOGGER.warn("Cannot read {}: {}", BLOCK_LIST, e.getMessage());
        }
    }

    long blockListModified() {
        try {
            return Files.getLastModifiedTime(data.resolve(BLOCK_LIST)).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }
}
