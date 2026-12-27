package de.perrzes.quadrocloud.controller.pack;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.api.proxy.ResourcePack;
import de.perrzes.quadrocloud.common.inject.HomeDirectory;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import de.perrzes.quadrocloud.controller.cluster.ClusterSettings;
import de.perrzes.quadrocloud.controller.database.DocumentDatabase;
import de.perrzes.quadrocloud.shield.edge.LocalPackSource;
import de.perrzes.quadrocloud.shield.edge.PackSource;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Optional;

@Singleton
public final class ResourcePacks implements PackSource {
    private static final List<String> PLUGIN_OUTPUTS =
            List.of(
                    "plugins/ItemsAdder/output/generated.zip",
                    "plugins/Nexo/pack/pack.zip",
                    "plugins/Oraxen/pack/pack.zip");

    private final Path home;
    private final LocalPackSource source;
    private final DocumentDatabase database;
    private final ClusterSettings settings;

    @Inject
    ResourcePacks(@HomeDirectory Path home, DocumentDatabase database, ClusterSettings settings) {
        this.home = home;
        this.source = new LocalPackSource(home.resolve("packs").resolve("java.zip"));
        this.database = database;
        this.settings = settings;
    }

    @Override
    public Optional<Path> file(String sha1) {
        return source.file(sha1);
    }

    public Optional<ResourcePack> offer() {
        if (settings.javaPort() == 0) {
            return Optional.empty();
        }
        return source.sha1().map(sha1 -> new ResourcePack(url(sha1), sha1, required()));
    }

    public boolean required() {
        return database.get("cloud", "pack-required").map(Boolean::parseBoolean).orElse(false);
    }

    public void required(boolean value) {
        database.put("cloud", "pack-required", Boolean.toString(value));
    }

    public String address() {
        return source.sha1().map(this::url).orElse("");
    }

    public Path path() {
        return source.path();
    }

    public void remove() throws IOException {
        Files.deleteIfExists(source.path());
    }

    public Path pull(String service) throws IOException {
        Path directory = home.resolve("services").resolve("static").resolve(service);
        if (!Files.isDirectory(directory)) {
            directory = home.resolve("services").resolve("temp").resolve(service);
        }
        for (String output : PLUGIN_OUTPUTS) {
            Path candidate = directory.resolve(output);
            if (Files.isRegularFile(candidate)) {
                Files.createDirectories(source.path().getParent());
                Path partial = source.path().resolveSibling("java.zip.part");
                Files.copy(candidate, partial, StandardCopyOption.REPLACE_EXISTING);
                Files.move(partial, source.path(), StandardCopyOption.REPLACE_EXISTING);
                return candidate;
            }
        }
        throw new IOException(
                "No pack in " + service + " (" + String.join(", ", PLUGIN_OUTPUTS) + ")");
    }

    private String url(String sha1) {
        InetSocketAddress address =
                InetSocketAddress.createUnresolved(settings.publicAddress(), settings.javaPort());
        return "http://" + NetworkAddresses.format(address) + "/pack/" + sha1 + ".zip";
    }
}
