package de.perrzes.quadrocloud.common.config;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.inject.Inject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.configurate.yaml.YamlConfigurationLoader;

public final class YamlLoader {
    private static final Logger LOGGER = LoggerFactory.getLogger(YamlLoader.class);

    private final Gson gson;

    @Inject
    public YamlLoader(Gson gson) {
        this.gson = gson;
    }

    public <T> T load(Path file, T defaults, Class<T> type) throws IOException {
        JsonObject merged = gson.toJsonTree(defaults).getAsJsonObject();
        if (Files.exists(file)) {
            Object raw = YamlConfigurationLoader.builder().path(file).build().load().raw();
            if (raw instanceof Map<?, ?>) {
                merge(merged, gson.toJsonTree(raw).getAsJsonObject(), "", file);
            } else if (raw != null) {
                throw new IOException(file.getFileName() + " must contain a YAML mapping");
            }
        }
        try {
            return gson.fromJson(merged, type);
        } catch (JsonParseException | IllegalArgumentException e) {
            throw new IOException(file.getFileName() + ": " + e.getMessage(), e);
        }
    }

    private void merge(JsonObject base, JsonObject user, String path, Path file) {
        boolean freeForm = base.isEmpty();
        for (Map.Entry<String, JsonElement> entry : user.entrySet()) {
            String key = entry.getKey();
            JsonElement value = entry.getValue();
            JsonElement current = base.get(key);
            if (current == null && !freeForm) {
                LOGGER.warn("{}: unknown setting '{}{}'", file.getFileName(), path, key);
            } else if (current != null && current.isJsonObject() && value.isJsonObject()) {
                merge(current.getAsJsonObject(), value.getAsJsonObject(), path + key + ".", file);
            } else {
                if ((key.equals("version") || key.equals("minClientVersion"))
                        && value.isJsonPrimitive()
                        && value.getAsJsonPrimitive().isNumber()) {
                    LOGGER.warn(
                            "{}: quote the version ({}: \"{}\")", file.getFileName(), key, value);
                }
                base.add(key, value);
            }
        }
    }
}
