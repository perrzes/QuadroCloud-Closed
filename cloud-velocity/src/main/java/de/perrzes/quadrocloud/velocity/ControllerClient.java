package de.perrzes.quadrocloud.velocity;

import com.google.gson.Gson;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.api.proxy.ProxySyncRequest;
import de.perrzes.quadrocloud.api.proxy.ProxySyncResponse;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

@Singleton
public final class ControllerClient {
    private final CloudEnvironment environment;
    private final Gson gson = new Gson();
    private final HttpClient client =
            HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .proxy(HttpClient.Builder.NO_PROXY)
                    .connectTimeout(Duration.ofSeconds(3))
                    .build();

    @Inject
    ControllerClient(CloudEnvironment environment) {
        this.environment = environment;
    }

    ProxySyncResponse sync(int players, Map<String, Integer> servers)
            throws IOException, InterruptedException {
        ProxySyncRequest body = new ProxySyncRequest(environment.service(), players, servers);
        HttpRequest request =
                HttpRequest.newBuilder(environment.controller().resolve("/v1/proxy/sync"))
                        .header("Authorization", "Bearer " + environment.token())
                        .timeout(Duration.ofSeconds(5))
                        .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                        .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IOException("The controller answered with HTTP " + response.statusCode());
        }
        return gson.fromJson(response.body(), ProxySyncResponse.class);
    }
}
