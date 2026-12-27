package de.perrzes.quadrocloud.node.software;

import com.google.gson.Gson;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.api.software.SoftwareType;
import de.perrzes.quadrocloud.common.inject.HomeDirectory;
import de.perrzes.quadrocloud.common.io.FileOperations;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public final class SoftwareRepository {
    private static final Logger LOGGER = LoggerFactory.getLogger(SoftwareRepository.class);
    private static final Pattern SAFE_FILE = Pattern.compile("[A-Za-z0-9._+-]+");
    private static final long CACHE_MILLIS = Duration.ofMinutes(30).toMillis();

    private record Cached(Artifact artifact, long at) {}

    private record Memo(String version, String fileName, int javaMinimum, List<String> jvmFlags) {}

    private final Path directory;
    private final Map<SoftwareType, SoftwareProvider> providers;
    private final ApiClient client;
    private final Gson gson;
    private final Clock clock;
    private final Map<String, Cached> cache = new HashMap<>();

    @Inject
    SoftwareRepository(
            @HomeDirectory Path home,
            Map<SoftwareType, SoftwareProvider> providers,
            ApiClient client,
            Gson gson,
            Clock clock) {
        this.directory = home.resolve("cache").resolve("software");
        this.providers = providers;
        this.client = client;
        this.gson = gson;
        this.clock = clock;
    }

    public synchronized Artifact fetch(SoftwareType type, String version, String build)
            throws IOException, InterruptedException {
        SoftwareProvider provider = providers.get(type);
        if (provider == null) {
            throw new IOException("No download provider for " + type);
        }
        String key = type + "-" + version + "-" + build;
        Cached cached = cache.get(key);
        if (cached != null
                && clock.millis() - cached.at() < CACHE_MILLIS
                && Files.exists(cached.artifact().file())) {
            return cached.artifact();
        }
        Path folder = directory.resolve(type.name().toLowerCase(Locale.ROOT));
        String memoName = version + (build.isEmpty() ? "" : "-" + build) + ".json";
        Path memo = FileOperations.resolveInside(folder, memoName);
        Artifact artifact;
        try {
            SoftwareRelease release = provider.resolve(version, build);
            Path file = download(folder, release);
            artifact =
                    new Artifact(
                            release.version(), file, release.javaMinimum(), release.jvmFlags());
            Memo stored =
                    new Memo(
                            release.version(),
                            release.fileName(),
                            release.javaMinimum(),
                            release.jvmFlags());
            FileOperations.writeAtomic(memo, gson.toJson(stored));
        } catch (IOException e) {
            artifact = recall(memo);
            if (artifact == null) {
                throw e;
            }
            LOGGER.warn(
                    "Download API unavailable ({}), using cached {}",
                    e.getMessage(),
                    artifact.file().getFileName());
        }
        cache.put(key, new Cached(artifact, clock.millis()));
        return artifact;
    }

    private Path download(Path folder, SoftwareRelease release)
            throws IOException, InterruptedException {
        if (release.fileName() == null
                || !SAFE_FILE.matcher(release.fileName()).matches()
                || release.checksum() == null
                || release.checksum().isEmpty()) {
            throw new IOException("Incomplete download information");
        }
        Path target = folder.resolve(release.fileName());
        if (Files.exists(target) && matches(target, release)) {
            return target;
        }
        LOGGER.info("Downloading {}", release.fileName());
        Files.createDirectories(folder);
        Path partial = folder.resolve(release.fileName() + ".part");
        client.download(release.url(), partial);
        if (!matches(partial, release)) {
            Files.deleteIfExists(partial);
            throw new IOException("Checksum mismatch for " + release.fileName());
        }
        Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING);
        return target;
    }

    private static boolean matches(Path file, SoftwareRelease release) throws IOException {
        return FileOperations.hash(file, release.checksumAlgorithm())
                .equalsIgnoreCase(release.checksum());
    }

    private Artifact recall(Path memo) throws IOException {
        if (!Files.exists(memo)) {
            return null;
        }
        Memo stored = gson.fromJson(Files.readString(memo), Memo.class);
        Path file = memo.resolveSibling(stored.fileName());
        return Files.exists(file)
                ? new Artifact(stored.version(), file, stored.javaMinimum(), stored.jvmFlags())
                : null;
    }
}
