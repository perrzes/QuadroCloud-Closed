package de.perrzes.quadrocloud.node.service;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.common.io.FileOperations;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public final class OrphanCleaner {
    static final String PROCESS_FILE = ".quadro-pid";
    private static final Logger LOGGER = LoggerFactory.getLogger(OrphanCleaner.class);

    private final ServiceDirectories directories;

    @Inject
    OrphanCleaner(ServiceDirectories directories) {
        this.directories = directories;
    }

    public void clean() {
        for (boolean persistent : new boolean[] {false, true}) {
            for (Path directory : children(directories.root(persistent))) {
                stopLeftover(directory.resolve(PROCESS_FILE));
                if (!persistent) {
                    delete(directory);
                }
            }
        }
    }

    private static List<Path> children(Path root) {
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        try (Stream<Path> entries = Files.list(root)) {
            return entries.filter(Files::isDirectory).toList();
        } catch (IOException e) {
            LOGGER.warn("Cannot list {}: {}", root, e.getMessage());
            return List.of();
        }
    }

    private static void delete(Path directory) {
        try {
            FileOperations.deleteTree(directory);
        } catch (IOException e) {
            LOGGER.warn("Cannot delete {}: {}", directory, e.getMessage());
        }
    }

    private static void stopLeftover(Path file) {
        if (!Files.exists(file)) {
            return;
        }
        try {
            String[] parts = Files.readString(file).strip().split(" ");
            long pid = Long.parseLong(parts[0]);
            long startedAt = Long.parseLong(parts[1]);
            ProcessHandle.of(pid)
                    .filter(handle ->
                            handle.info().startInstant().map(Instant::toEpochMilli).orElse(-1L)
                                    == startedAt)
                    .ifPresent(handle -> stop(handle, file.getParent()));
            Files.deleteIfExists(file);
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Ignoring invalid process file {}: {}", file, e.getMessage());
        }
    }

    private static void stop(ProcessHandle handle, Path directory) {
        LOGGER.warn(
                "Stopping orphaned server process {} ({})", handle.pid(), directory.getFileName());
        handle.destroy();
        try {
            handle.onExit().get(60, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException e) {
            handle.destroyForcibly();
        }
    }
}
