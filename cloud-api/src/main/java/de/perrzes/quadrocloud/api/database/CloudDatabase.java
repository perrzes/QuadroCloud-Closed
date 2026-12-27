package de.perrzes.quadrocloud.api.database;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.regex.Pattern;

public final class CloudDatabase {
    private static final Pattern COLLECTION = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9_:-][A-Za-z0-9_.:-]{0,127}");

    private final URI base;
    private final String token;
    private final HttpClient client =
            HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .proxy(HttpClient.Builder.NO_PROXY)
                    .connectTimeout(Duration.ofSeconds(3))
                    .build();

    public CloudDatabase(URI controller, String token) {
        this.base = controller;
        this.token = token;
    }

    public static Optional<CloudDatabase> fromEnvironment() {
        String url = System.getenv("QUADRO_DATABASE_URL");
        String token = System.getenv("QUADRO_DATABASE_TOKEN");
        return url == null || token == null
                ? Optional.empty()
                : Optional.of(new CloudDatabase(URI.create(url), token));
    }

    public CompletableFuture<Optional<String>> get(String collection, String key) {
        return send(request(path(collection, key)).GET())
                .thenApply(response ->
                        response.statusCode() == 404
                                ? Optional.empty()
                                : Optional.of(success(response)));
    }

    public CompletableFuture<Void> put(String collection, String key, String value) {
        return send(request(path(collection, key)).PUT(HttpRequest.BodyPublishers.ofString(value)))
                .thenAccept(CloudDatabase::success);
    }

    public CompletableFuture<Void> delete(String collection, String key) {
        return send(request(path(collection, key)).DELETE()).thenAccept(CloudDatabase::success);
    }

    public CompletableFuture<Long> add(String collection, String key, long amount) {
        return send(request(path(collection, key) + "?add=" + amount)
                        .POST(HttpRequest.BodyPublishers.noBody()))
                .thenApply(response -> Long.parseLong(success(response)));
    }

    public CompletableFuture<List<String>> keys(String collection) {
        return send(request(path(collection, null)).GET())
                .thenApply(response ->
                        Arrays.stream(success(response).split("[\\[\\]\",]"))
                                .filter(part -> !part.isEmpty())
                                .toList());
    }

    private static String path(String collection, String key) {
        if (!COLLECTION.matcher(collection).matches()) {
            throw new IllegalArgumentException("Invalid collection: " + collection);
        }
        if (key == null) {
            return "/v1/db/" + collection;
        }
        if (!KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Invalid key: " + key);
        }
        return "/v1/db/" + collection + "/" + key;
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(base.resolve(path))
                .header("Authorization", "Bearer " + token)
                .timeout(Duration.ofSeconds(5));
    }

    private CompletableFuture<HttpResponse<String>> send(HttpRequest.Builder request) {
        return client.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String success(HttpResponse<String> response) {
        if (response.statusCode() / 100 != 2) {
            throw new CompletionException(
                    new IOException("Database answered with HTTP " + response.statusCode()));
        }
        return response.body();
    }
}
