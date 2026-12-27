package de.perrzes.quadrocloud.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.perrzes.quadrocloud.common.io.FileOperations;
import de.perrzes.quadrocloud.common.net.CidrSet;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CommonTest {
    @Test
    void cidrSetMatchesRanges() throws IOException {
        CidrSet set = CidrSet.of(List.of("10.0.0.0/8", "192.168.1.7", "2001:db8::/32"));
        assertTrue(set.contains(NetworkAddresses.literal("10.200.3.4")));
        assertTrue(set.contains(NetworkAddresses.literal("192.168.1.7")));
        assertTrue(set.contains(NetworkAddresses.literal("2001:db8::1")));
        assertFalse(set.contains(NetworkAddresses.literal("192.168.1.8")));
    }

    @Test
    void publicAddressesAreRefused() {
        NetworkAddresses.requirePrivate("x", new InetSocketAddress("10.77.0.2", 1));
        assertThrows(
                IllegalArgumentException.class,
                () -> NetworkAddresses.requirePrivate("x", new InetSocketAddress("0.0.0.0", 1)));
        assertThrows(
                IllegalArgumentException.class,
                () -> NetworkAddresses.requirePrivate("x", new InetSocketAddress("8.8.8.8", 1)));
    }

    @Test
    void archivesCannotEscapeTheirDirectory(@TempDir Path directory) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("../escaped.txt"));
            zip.write(1);
        }
        Path target = directory.resolve("target");
        assertThrows(
                IOException.class,
                () -> FileOperations.unzip(new ByteArrayInputStream(bytes.toByteArray()), target));
        assertFalse(Files.exists(directory.resolve("escaped.txt")));
    }

    @Test
    void zipRoundTrip(@TempDir Path directory) throws IOException {
        Path source = Files.createDirectories(directory.resolve("source/plugins"));
        Files.writeString(source.resolve("a.txt"), "hello");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        FileOperations.zip(directory.resolve("source"), bytes);
        FileOperations.unzip(
                new ByteArrayInputStream(bytes.toByteArray()), directory.resolve("copy"));
        assertEquals("hello", Files.readString(directory.resolve("copy/plugins/a.txt")));
    }
}
