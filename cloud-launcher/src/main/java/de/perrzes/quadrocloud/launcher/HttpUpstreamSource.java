package de.perrzes.quadrocloud.launcher;

import com.google.gson.Gson;
import de.perrzes.quadrocloud.api.cluster.EdgeUpstreams;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import de.perrzes.quadrocloud.shield.edge.UpstreamSource;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class HttpUpstreamSource implements UpstreamSource {
    private static final Logger LOGGER = LoggerFactory.getLogger(HttpUpstreamSource.class);

    private final HttpRequest request;
    private final Gson gson;
    private final HttpClient client =
            HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .connectTimeout(Duration.ofSeconds(3))
                    .build();
    private volatile List<InetSocketAddress> java = List.of();
    private volatile List<InetSocketAddress> bedrock = List.of();
    private volatile boolean connected = true;

    HttpUpstreamSource(String controller, String token, Gson gson) {
        this.request =
                HttpRequest.newBuilder(URI.create(controller).resolve("/v1/edge/upstreams"))
                        .header("Authorization", "Bearer " + token)
                        .timeout(Duration.ofSeconds(3))
                        .build();
        this.gson = gson;
    }

    @Override
    public List<InetSocketAddress> upstreams() {
        refresh();
        return java;
    }

    @Override
    public List<InetSocketAddress> bedrockUpstreams() {
        return bedrock;
    }

    private void refresh() {
        try {
            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IOException("HTTP " + response.statusCode());
            }
            EdgeUpstreams upstreams = gson.fromJson(response.body(), EdgeUpstreams.class);
            java = parse(upstreams.java(), 25577);
            bedrock = parse(upstreams.bedrock(), 19132);
            connected = true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | RuntimeException e) {
            if (connected) {
                connected = false;
                LOGGER.warn(
                        "Cannot reach the controller, keeping known proxies: {}", e.getMessage());
            }
        }
    }

    private static List<InetSocketAddress> parse(List<String> addresses, int defaultPort) {
        return addresses.stream()
                .map(address -> NetworkAddresses.parse(address, defaultPort))
                .toList();
    }
}
