package de.perrzes.quadrocloud.node.link;

import com.google.gson.Gson;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.api.cluster.ControllerLink;
import de.perrzes.quadrocloud.api.cluster.NodeHeartbeat;
import de.perrzes.quadrocloud.api.cluster.NodeInstructions;
import de.perrzes.quadrocloud.common.io.FileOperations;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

@Singleton
public final class HttpControllerLink implements ControllerLink {
    private final URI controller;
    private final String token;
    private final Gson gson;
    private final HttpClient client =
            HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(Duration.ofSeconds(5))
                    .build();

    @Inject
    HttpControllerLink(RemoteControllerSettings settings, Gson gson) {
        this.controller = URI.create(settings.controller());
        this.token = settings.token();
        this.gson = gson;
    }

    @Override
    public NodeInstructions heartbeat(NodeHeartbeat heartbeat)
            throws IOException, InterruptedException {
        HttpRequest request =
                request("/v1/node/heartbeat")
                        .POST(
                                HttpRequest.BodyPublishers.ofString(
                                        gson.toJson(heartbeat), StandardCharsets.UTF_8))
                        .build();
        HttpResponse<String> response =
                client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        requireSuccess(response.statusCode());
        return gson.fromJson(response.body(), NodeInstructions.class);
    }

    @Override
    public synchronized void syncTemplate(String name, Path templateDirectory)
            throws IOException, InterruptedException {
        Path marker = templateDirectory.resolveSibling("." + name + ".etag");
        String known = Files.exists(marker) ? Files.readString(marker) : "none";
        HttpRequest request =
                request("/v1/node/template?name=" + name)
                        .header("If-None-Match", known)
                        .GET()
                        .build();
        HttpResponse<InputStream> response =
                client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream body = response.body()) {
            if (response.statusCode() == 304) {
                return;
            }
            requireSuccess(response.statusCode());
            Files.deleteIfExists(marker);
            FileOperations.deleteTree(templateDirectory);
            FileOperations.unzip(body, templateDirectory);
        }
        Files.writeString(marker, response.headers().firstValue("ETag").orElse("none"));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(controller.resolve(path))
                .header("Authorization", "Bearer " + token)
                .timeout(Duration.ofSeconds(60));
    }

    private static void requireSuccess(int status) throws IOException {
        if (status == 401 || status == 403) {
            throw new IOException("The controller rejected the node token");
        }
        if (status != 200) {
            throw new IOException("The controller answered with HTTP " + status);
        }
    }
}
