package de.perrzes.quadrocloud.controller.api;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.perrzes.quadrocloud.api.cluster.EdgeUpstreams;
import de.perrzes.quadrocloud.api.cluster.NodeHeartbeat;
import de.perrzes.quadrocloud.api.proxy.ProxySyncRequest;
import de.perrzes.quadrocloud.api.proxy.ProxySyncResponse;
import de.perrzes.quadrocloud.api.proxy.ResourcePack;
import de.perrzes.quadrocloud.common.inject.HomeDirectory;
import de.perrzes.quadrocloud.common.io.FileOperations;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import de.perrzes.quadrocloud.controller.ControllerSettings;
import de.perrzes.quadrocloud.controller.cluster.ClusterController;
import de.perrzes.quadrocloud.controller.pack.ResourcePacks;
import de.perrzes.quadrocloud.controller.security.SecretStore;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public final class ApiServer {
    private static final Logger LOGGER = LoggerFactory.getLogger(ApiServer.class);
    private static final int MAX_BODY_BYTES = 4 * 1024 * 1024;
    private static final Pattern TEMPLATE_QUERY = Pattern.compile("name=([A-Za-z0-9_-]{1,32})");

    @FunctionalInterface
    private interface Endpoint {
        void handle(HttpExchange exchange) throws IOException;
    }

    private final ControllerSettings settings;
    private final SecretStore secrets;
    private final ClusterController cluster;
    private final Gson gson;
    private final Path templates;
    private final DatabaseEndpoint database;
    private final ResourcePacks packs;
    private HttpServer server;
    private ExecutorService executor;

    @Inject
    ApiServer(
            ControllerSettings settings,
            SecretStore secrets,
            ClusterController cluster,
            Gson gson,
            @HomeDirectory Path home,
            DatabaseEndpoint database,
            ResourcePacks packs) {
        this.packs = packs;
        this.database = database;
        this.settings = settings;
        this.secrets = secrets;
        this.cluster = cluster;
        this.gson = gson;
        this.templates = home.resolve("templates");
    }

    public void start() throws IOException {
        InetSocketAddress address =
                NetworkAddresses.requirePrivate(
                        "controller.bind", NetworkAddresses.parse(settings.bind(), 8585));
        server = HttpServer.create(address, 128);
        route("/v1/node/heartbeat", "POST", secrets.nodeToken(), this::heartbeat);
        route("/v1/node/template", "GET", secrets.nodeToken(), this::template);
        route("/v1/proxy/sync", "POST", secrets.proxyToken(), this::proxySync);
        route("/v1/edge/upstreams", "GET", secrets.edgeToken(), this::upstreams);
        route("/v1/edge/pack", "GET", secrets.edgeToken(), this::pack);
        databaseRoute();
        executor = Executors.newVirtualThreadPerTaskExecutor();
        server.setExecutor(executor);
        server.start();
        LOGGER.info("Controller API listening on {}", NetworkAddresses.format(address));
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
            executor.shutdownNow();
        }
    }

    private void route(String path, String method, String token, Endpoint endpoint) {
        byte[] expected = ("Bearer " + token).getBytes(StandardCharsets.UTF_8);
        server.createContext(
                path,
                exchange -> {
                    try {
                        if (!exchange.getRequestURI().getPath().equals(path)) {
                            send(exchange, 404, "");
                        } else if (!authorized(exchange, expected)) {
                            send(exchange, 401, "");
                        } else if (!exchange.getRequestMethod().equals(method)) {
                            send(exchange, 405, "");
                        } else {
                            endpoint.handle(exchange);
                        }
                    } catch (IOException | RuntimeException e) {
                        LOGGER.warn("API request {} failed: {}", path, e.toString());
                    } finally {
                        exchange.close();
                    }
                });
    }

    private void databaseRoute() {
        byte[] expected = ("Bearer " + secrets.databaseToken()).getBytes(StandardCharsets.UTF_8);
        server.createContext(
                DatabaseEndpoint.PATH,
                exchange -> {
                    try {
                        if (authorized(exchange, expected)) {
                            database.handle(exchange);
                        } else {
                            send(exchange, 401, "");
                        }
                    } catch (IOException | RuntimeException e) {
                        LOGGER.warn("Database request failed: {}", e.toString());
                    } finally {
                        exchange.close();
                    }
                });
    }

    private void heartbeat(HttpExchange exchange) throws IOException {
        Optional<NodeHeartbeat> heartbeat = body(exchange, NodeHeartbeat.class);
        if (heartbeat.isPresent()) {
            send(exchange, 200, gson.toJson(cluster.heartbeat(heartbeat.get())));
        }
    }

    private void proxySync(HttpExchange exchange) throws IOException {
        Optional<ProxySyncRequest> request = body(exchange, ProxySyncRequest.class);
        if (request.isEmpty()) {
            return;
        }
        Optional<ProxySyncResponse> response = cluster.proxySync(request.get());
        if (response.isPresent()) {
            ProxySyncResponse body =
                    new ProxySyncResponse(
                            response.get().servers(),
                            response.get().maintenance(),
                            packs.offer().orElse(null));
            send(exchange, 200, gson.toJson(body));
        } else {
            send(exchange, 404, "");
        }
    }

    private void pack(HttpExchange exchange) throws IOException {
        Optional<ResourcePack> offer = packs.offer();
        if (offer.isEmpty()) {
            send(exchange, 404, "");
            return;
        }
        String sha1 = offer.get().sha1();
        if (sha1.equals(exchange.getRequestHeaders().getFirst("If-None-Match"))) {
            exchange.sendResponseHeaders(304, -1);
            return;
        }
        Path file = packs.file(sha1).orElseThrow(() -> new IOException("The pack changed"));
        exchange.getResponseHeaders().set("ETag", sha1);
        exchange.getResponseHeaders().set("Content-Type", "application/zip");
        exchange.sendResponseHeaders(200, Files.size(file));
        try (OutputStream out = exchange.getResponseBody()) {
            Files.copy(file, out);
        }
    }

    private void upstreams(HttpExchange exchange) throws IOException {
        EdgeUpstreams upstreams =
                new EdgeUpstreams(
                        cluster.upstreams().stream().map(NetworkAddresses::format).toList(),
                        cluster.bedrockUpstreams().stream().map(NetworkAddresses::format).toList());
        send(exchange, 200, gson.toJson(upstreams));
    }

    private void template(HttpExchange exchange) throws IOException {
        String query = exchange.getRequestURI().getQuery();
        Matcher matcher = TEMPLATE_QUERY.matcher(query == null ? "" : query);
        if (!matcher.matches()) {
            send(exchange, 400, "");
            return;
        }
        Path template = templates.resolve(matcher.group(1));
        String fingerprint = FileOperations.fingerprint(template);
        if (fingerprint.equals(exchange.getRequestHeaders().getFirst("If-None-Match"))) {
            exchange.sendResponseHeaders(304, -1);
            return;
        }
        exchange.getResponseHeaders().set("ETag", fingerprint);
        exchange.getResponseHeaders().set("Content-Type", "application/zip");
        exchange.sendResponseHeaders(200, 0);
        try (OutputStream out = exchange.getResponseBody()) {
            FileOperations.zip(template, out);
        }
    }

    private <T> Optional<T> body(HttpExchange exchange, Class<T> type) throws IOException {
        byte[] content;
        try (InputStream in = exchange.getRequestBody()) {
            content = in.readNBytes(MAX_BODY_BYTES + 1);
        }
        if (content.length > MAX_BODY_BYTES) {
            send(exchange, 413, "");
            return Optional.empty();
        }
        try {
            T value = gson.fromJson(new String(content, StandardCharsets.UTF_8), type);
            if (value != null) {
                return Optional.of(value);
            }
        } catch (JsonParseException e) {
            LOGGER.warn("Invalid request body: {}", e.getMessage());
        }
        send(exchange, 400, "");
        return Optional.empty();
    }

    private static boolean authorized(HttpExchange exchange, byte[] expected) {
        String header = exchange.getRequestHeaders().getFirst("Authorization");
        return header != null
                && MessageDigest.isEqual(expected, header.getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] content = body.getBytes(StandardCharsets.UTF_8);
        if (content.length > 0) {
            exchange.getResponseHeaders().set("Content-Type", "application/json");
        }
        exchange.sendResponseHeaders(status, content.length == 0 ? -1 : content.length);
        if (content.length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(content);
            }
        }
    }
}
