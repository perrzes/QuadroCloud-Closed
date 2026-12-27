package de.perrzes.quadrocloud.node.service;

import com.google.inject.Singleton;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public final class WarmUpGate {
    private static final Logger LOGGER = LoggerFactory.getLogger(WarmUpGate.class);
    private static final String MARKER = ".warm";

    final class Ticket implements AutoCloseable {
        private final String key;
        private final Semaphore permit;
        private boolean released;

        private Ticket(String key, Semaphore permit) {
            this.key = key;
            this.permit = permit;
        }

        void succeeded() {
            if (permit != null) {
                try {
                    Files.writeString(Path.of(key, MARKER), "");
                } catch (IOException e) {
                    LOGGER.warn("Cannot mark {} as warm: {}", key, e.getMessage());
                }
            }
            close();
        }

        @Override
        public synchronized void close() {
            if (permit != null && !released) {
                released = true;
                permit.release();
            }
        }
    }

    private final Map<String, Semaphore> permits = new ConcurrentHashMap<>();

    Ticket enter(String key) throws InterruptedException {
        if (key.isEmpty() || Files.exists(Path.of(key, MARKER))) {
            return new Ticket(key, null);
        }
        Semaphore permit = permits.computeIfAbsent(key, ignored -> new Semaphore(1, true));
        permit.acquire();
        if (Files.exists(Path.of(key, MARKER))) {
            permit.release();
            return new Ticket(key, null);
        }
        return new Ticket(key, permit);
    }
}
