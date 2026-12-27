package de.perrzes.quadrocloud.node.service;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Properties;

record GuardStatus(long time, int players, boolean stopping, String restart) {
    static final String FILE = "quadro-guard.status";

    static Optional<GuardStatus> read(Path directory) {
        Path file = directory.resolve(FILE);
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
            return Optional.of(
                    new GuardStatus(
                            Long.parseLong(properties.getProperty("time", "0")),
                            Integer.parseInt(properties.getProperty("players", "0")),
                            Boolean.parseBoolean(properties.getProperty("stopping", "false")),
                            properties.getProperty("restart", "")));
        } catch (IOException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
