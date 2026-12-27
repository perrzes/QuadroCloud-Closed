package de.perrzes.quadrocloud.shield.edge;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.shield.settings.EdgeSettings;
import de.perrzes.quadrocloud.shield.settings.ShieldSettings;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Singleton
final class StatusResponder {
    private static final int MAX_CACHED_VERSIONS = 64;

    private final EdgeSettings settings;
    private final ShieldSettings shieldSettings;
    private final UpstreamRegistry registry;
    private final Map<Integer, String> cache = new ConcurrentHashMap<>();

    @Inject
    StatusResponder(
            EdgeSettings settings, ShieldSettings shieldSettings, UpstreamRegistry registry) {
        this.settings = settings;
        this.shieldSettings = shieldSettings;
        this.registry = registry;
    }

    String statusJson(int protocolVersion) {
        if (cache.size() > MAX_CACHED_VERSIONS) {
            cache.clear();
        }
        return cache.computeIfAbsent(protocolVersion, this::build);
    }

    void invalidate() {
        cache.clear();
    }

    private String build(int protocolVersion) {
        List<Upstream> live =
                registry.all().stream()
                        .filter(upstream -> upstream.healthy() && upstream.status() != null)
                        .toList();
        JsonObject json =
                live.isEmpty()
                        ? new JsonObject()
                        : JsonParser.parseString(live.get(0).status().json()).getAsJsonObject();

        JsonObject version =
                json.has("version") ? json.getAsJsonObject("version") : new JsonObject();
        if (live.isEmpty()) {
            version.addProperty("name", "Offline");
            version.addProperty("protocol", -1);
        } else {
            version.addProperty("protocol", protocolVersion);
        }
        json.add("version", version);

        JsonObject players = new JsonObject();
        int advertised = live.stream().mapToInt(u -> u.status().max()).max().orElse(0);
        players.addProperty("max", settings.maxPlayers() > 0 ? settings.maxPlayers() : advertised);
        players.addProperty("online", live.stream().mapToInt(u -> u.status().online()).sum());
        json.add("players", players);

        if (!settings.motd().isEmpty() || live.isEmpty()) {
            JsonObject description = new JsonObject();
            description.addProperty(
                    "text",
                    settings.motd().isEmpty()
                            ? shieldSettings.messages().starting()
                            : settings.motd());
            json.add("description", description);
        }
        return json.toString();
    }
}
