package de.perrzes.quadrocloud.node.software;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

@Singleton
public final class ApiClient {
    private final DownloadSettings settings;
    private final Gson gson;
    private final HttpClient client =
            HttpClient.newBuilder()
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(Duration.ofSeconds(15))
                    .build();

    @Inject
    ApiClient(DownloadSettings settings, Gson gson) {
        this.settings = settings;
        this.gson = gson;
    }

    <T> T get(String url, Class<T> type) throws IOException, InterruptedException {
        HttpRequest request =
                request(url, Duration.ofSeconds(30)).header("Accept", "application/json").build();
        HttpResponse<String> response =
                client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw new IOException("HTTP " + response.statusCode() + " from " + url);
        }
        try {
            T result = gson.fromJson(response.body(), type);
            if (result == null) {
                throw new IOException("Empty response from " + url);
            }
            return result;
        } catch (JsonParseException e) {
            throw new IOException("Unexpected response from " + url, e);
        }
    }

    void download(String url, Path target) throws IOException, InterruptedException {
        Files.deleteIfExists(target);
        HttpResponse<Path> response =
                client.send(
                        request(url, Duration.ofMinutes(10)).build(),
                        HttpResponse.BodyHandlers.ofFile(target));
        if (response.statusCode() != 200) {
            Files.deleteIfExists(target);
            throw new IOException("Download failed with HTTP " + response.statusCode());
        }
    }

    private HttpRequest.Builder request(String url, Duration timeout) throws IOException {
        if (!url.startsWith("https://")) {
            throw new IOException("Refusing insecure download: " + url);
        }
        return HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", settings.userAgent())
                .timeout(timeout);
    }
}
