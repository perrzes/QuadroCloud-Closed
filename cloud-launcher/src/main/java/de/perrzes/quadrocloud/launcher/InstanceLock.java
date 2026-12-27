package de.perrzes.quadrocloud.launcher;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

final class InstanceLock {
    private InstanceLock() {}

    static void acquire(Path home) throws IOException {
        Path file = home.resolve("data").resolve(".lock");
        Files.createDirectories(file.getParent());
        FileChannel channel =
                FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            if (channel.tryLock() != null) {
                return;
            }
        } catch (OverlappingFileLockException ignored) {
        }
        channel.close();
        throw new IOException("Another instance is already running in " + home);
    }
}
