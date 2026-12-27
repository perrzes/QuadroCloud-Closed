package de.perrzes.quadrocloud.launcher;

import de.perrzes.quadrocloud.shield.edge.LocalPackSource;
import de.perrzes.quadrocloud.shield.edge.PackSource;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class RemotePackSource implements PackSource {
    private static final Logger LOGGER = LoggerFactory.getLogger(RemotePackSource.class);

    private final URI address;
    private final String token;
    private final LocalPackSource local;
    private final HttpClient client =
            HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(Duration.ofSeconds(3))
                    .build();

    RemotePackSource(String controller, String token, Path cache) {
        this.address = URI.create(controller).resolve("/v1/edge/pack");
        this.token = token;
        this.local = new LocalPackSource(cache.resolve("pack.zip"));
        ScheduledExecutorService executor =
                Executors.newSingleThreadScheduledExecutor(
                        Thread.ofPlatform().name("pack-sync").daemon().factory());
        executor.scheduleWithFixedDelay(this::refresh, 0, 30, TimeUnit.SECONDS);
    }

    @Override
    public Optional<Path> file(String sha1) {
        return local.file(sha1);
    }

    private void refresh() {
        try {
            download();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            LOGGER.debug("Cannot sync the resource pack: {}", e.getMessage());
        }
    }

    private void download() throws IOException, InterruptedException {
        Path target = local.path();
        Files.createDirectories(target.getParent());
        Path partial = target.resolveSibling("pack.zip.part");
        HttpRequest request =
                HttpRequest.newBuilder(address)
                        .header("Authorization", "Bearer " + token)
                        .header("If-None-Match", local.sha1().orElse(""))
                        .timeout(Duration.ofMinutes(10))
                        .build();
        HttpResponse<Path> response =
                client.send(request, HttpResponse.BodyHandlers.ofFile(partial));
        switch (response.statusCode()) {
            case 200 -> Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING);
            case 404 -> Files.deleteIfExists(target);
            default -> {}
        }
        Files.deleteIfExists(partial);
    }
}
