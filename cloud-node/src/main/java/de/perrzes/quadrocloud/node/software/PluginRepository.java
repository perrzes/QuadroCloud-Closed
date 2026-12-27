package de.perrzes.quadrocloud.node.software;

import com.google.gson.Gson;
import com.google.inject.Inject;
import com.google.inject.Singleton;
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
import java.util.Map;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public final class PluginRepository {
    private static final Logger LOGGER = LoggerFactory.getLogger(PluginRepository.class);
    private static final String GEYSERMC = "https://download.geysermc.org/v2/projects/";
    private static final String GITHUB = "https://api.github.com/repos/";
    private static final String CONSOLES_ASSET = "MCXboxBroadcastExtension.jar";
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9._+-]+");
    private static final Pattern SHA256 = Pattern.compile("[0-9a-fA-F]{64}");
    private static final long CACHE_MILLIS = Duration.ofHours(6).toMillis();

    public enum Plugin {
        GEYSER("Geyser-Velocity.jar"),
        FLOODGATE("floodgate-velocity.jar"),
        CONSOLES_EXTENSION(CONSOLES_ASSET),
        VIA_VERSION("ViaVersion.jar"),
        VIA_BACKWARDS("ViaBackwards.jar");

        private final String file;

        Plugin(String file) {
            this.file = file;
        }

        public String file() {
            return file;
        }
    }

    private record Build(String version, int build, Map<String, Download> downloads) {}

    private record Download(String sha256) {}

    private record Release(List<Asset> assets) {}

    private record Asset(String name, String digest, String browser_download_url) {}

    private record Source(String url, String sha256) {}

    private final Path directory;
    private final ApiClient client;
    private final Gson gson;
    private final Clock clock;
    private final Map<Plugin, Long> checked = new HashMap<>();

    @Inject
    PluginRepository(@HomeDirectory Path home, ApiClient client, Gson gson, Clock clock) {
        this.directory = home.resolve("cache").resolve("plugins");
        this.client = client;
        this.gson = gson;
        this.clock = clock;
    }

    public synchronized Path fetch(Plugin plugin) throws IOException, InterruptedException {
        Path target = directory.resolve(plugin.file());
        if (Files.exists(target)
                && clock.millis() - checked.getOrDefault(plugin, 0L) < CACHE_MILLIS) {
            return target;
        }
        try {
            update(plugin, target);
        } catch (IOException e) {
            if (!Files.exists(target)) {
                throw e;
            }
            LOGGER.warn(
                    "Cannot update {}, using the cached file: {}", plugin.file(), e.getMessage());
        }
        checked.put(plugin, clock.millis());
        return target;
    }

    private void update(Plugin plugin, Path target) throws IOException, InterruptedException {
        Source source =
                switch (plugin) {
                    case GEYSER -> geysermc("geyser");
                    case FLOODGATE -> geysermc("floodgate");
                    case CONSOLES_EXTENSION ->
                            github("MCXboxBroadcast/Broadcaster", CONSOLES_ASSET::equals);
                    case VIA_VERSION -> via("ViaVersion");
                    case VIA_BACKWARDS -> via("ViaBackwards");
                };
        if (Files.exists(target)
                && FileOperations.hash(target, "SHA-256").equalsIgnoreCase(source.sha256())) {
            return;
        }
        LOGGER.info("Downloading {}", plugin.file());
        Files.createDirectories(directory);
        Path partial = directory.resolve(plugin.file() + ".part");
        client.download(source.url(), partial);
        if (!FileOperations.hash(partial, "SHA-256").equalsIgnoreCase(source.sha256())) {
            Files.deleteIfExists(partial);
            throw new IOException("Checksum mismatch for " + plugin.file());
        }
        Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING);
    }

    private Source geysermc(String project) throws IOException, InterruptedException {
        String base = GEYSERMC + project + "/versions/";
        Build latest = client.get(base + "latest/builds/latest", Build.class);
        Download download = latest.downloads() == null ? null : latest.downloads().get("velocity");
        if (download == null
                || latest.version() == null
                || !SAFE.matcher(latest.version()).matches()) {
            throw new IOException("No Velocity download for " + project);
        }
        String url = base + latest.version() + "/builds/" + latest.build() + "/downloads/velocity";
        return source(url, download.sha256());
    }

    private Source via(String project) throws IOException, InterruptedException {
        Pattern jar = Pattern.compile(project + "-[0-9]+(\\.[0-9]+)*\\.jar");
        return github("ViaVersion/" + project, name -> jar.matcher(name).matches());
    }

    private Source github(String repository, Predicate<String> asset)
            throws IOException, InterruptedException {
        Release release = client.get(GITHUB + repository + "/releases/latest", Release.class);
        Asset match =
                release.assets() == null
                        ? null
                        : release.assets().stream()
                                .filter(candidate -> candidate.name() != null)
                                .filter(candidate -> asset.test(candidate.name()))
                                .findFirst()
                                .orElse(null);
        if (match == null || match.digest() == null || !match.digest().startsWith("sha256:")) {
            throw new IOException("No verifiable download in " + repository);
        }
        return source(match.browser_download_url(), match.digest().substring("sha256:".length()));
    }

    private Source source(String url, String sha256) throws IOException {
        if (url == null || sha256 == null || !SHA256.matcher(sha256).matches()) {
            throw new IOException("Incomplete download information");
        }
        return new Source(url, sha256);
    }
}
