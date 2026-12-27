package de.perrzes.quadrocloud.shield;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.inject.Guice;
import com.google.inject.Injector;
import com.google.inject.multibindings.OptionalBinder;
import de.perrzes.quadrocloud.common.inject.CommonModule;
import de.perrzes.quadrocloud.common.io.FileOperations;
import de.perrzes.quadrocloud.common.minecraft.MinecraftPackets;
import de.perrzes.quadrocloud.common.minecraft.ServerListPing;
import de.perrzes.quadrocloud.common.minecraft.VarInts;
import de.perrzes.quadrocloud.shield.edge.EdgeServer;
import de.perrzes.quadrocloud.shield.edge.LocalPackSource;
import de.perrzes.quadrocloud.shield.edge.PackSource;
import de.perrzes.quadrocloud.shield.edge.UpstreamSource;
import de.perrzes.quadrocloud.shield.settings.BedrockSettings;
import de.perrzes.quadrocloud.shield.settings.EdgeMode;
import de.perrzes.quadrocloud.shield.settings.EdgeSettings;
import de.perrzes.quadrocloud.shield.settings.ShieldSettings;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EdgeServerTest {
    private static final byte[] PROXY_SIGNATURE = {
        0x0D, 0x0A, 0x0D, 0x0A, 0x00, 0x0D, 0x0A, 0x51, 0x55, 0x49, 0x54, 0x0A
    };

    private final BlockingQueue<byte[]> received = new LinkedBlockingQueue<>();
    private ServerSocket upstream;
    private EdgeServer edge;
    private Path pack;

    @BeforeEach
    void setUp(@TempDir Path home) throws IOException {
        pack = home.resolve("java.zip");
        Files.writeString(pack, "textures");
        upstream = new ServerSocket();
        upstream.bind(new InetSocketAddress("127.0.0.1", 0));
        Thread.ofVirtual().start(this::serve);
        EdgeSettings settings =
                new EdgeSettings(
                        EdgeMode.EMBEDDED,
                        "127.0.0.1:0",
                        "",
                        "",
                        0,
                        false,
                        1000,
                        10,
                        List.of(),
                        List.of(),
                        List.of(),
                        new BedrockSettings(false, "127.0.0.1:0", List.of(), 1));
        InetSocketAddress target = (InetSocketAddress) upstream.getLocalSocketAddress();
        Injector injector =
                Guice.createInjector(
                        new CommonModule(home),
                        new ShieldModule(ShieldSettings.defaults(), settings),
                        binder -> {
                            binder.bind(UpstreamSource.class).toInstance(() -> List.of(target));
                            OptionalBinder.newOptionalBinder(binder, PackSource.class)
                                    .setBinding()
                                    .toInstance(new LocalPackSource(pack));
                        });
        edge = injector.getInstance(EdgeServer.class);
        edge.start();
        edge.refreshUpstreams();
    }

    @AfterEach
    void tearDown() throws IOException {
        edge.stop();
        upstream.close();
    }

    @Test
    void answersStatusFromItsCache() throws IOException {
        ServerListPing.Result result = ServerListPing.ping(edge.address(), 3000, false);
        assertEquals(7, result.online());
        assertEquals(50, result.max());
    }

    @Test
    void forwardsLoginsWithTheRealAddress() throws Exception {
        received.clear();
        try (Socket client = new Socket()) {
            client.connect(edge.address(), 3000);
            client.getOutputStream().write(MinecraftPackets.handshake(774, "play", 25565, 2));
            client.getOutputStream().write(loginStart("Steve"));
            byte[] data;
            do {
                data = received.poll(5, TimeUnit.SECONDS);
            } while (data != null && !new String(data, StandardCharsets.UTF_8).contains("Steve"));
            byte[] signature = new byte[PROXY_SIGNATURE.length];
            System.arraycopy(data, 0, signature, 0, signature.length);
            assertArrayEquals(PROXY_SIGNATURE, signature);
        }
    }

    @Test
    void servesTheResourcePackOverHttp() throws IOException {
        String sha1 = FileOperations.hash(pack, "SHA-1");
        try (Socket client = new Socket()) {
            client.connect(edge.address(), 3000);
            client.setSoTimeout(5000);
            client.getOutputStream()
                    .write(
                            ("GET /pack/" + sha1 + ".zip HTTP/1.1\r\nHost: x\r\n\r\n")
                                    .getBytes(StandardCharsets.US_ASCII));
            String response =
                    new String(client.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(response.startsWith("HTTP/1.1 200"), response);
            assertTrue(response.endsWith("textures"), response);
        }
    }

    @Test
    void closesConnectionsThatSendGarbage() throws IOException {
        try (Socket client = new Socket()) {
            client.connect(edge.address(), 3000);
            client.setSoTimeout(5000);
            client.getOutputStream().write(new byte[] {(byte) 0xFF, (byte) 0xFF, (byte) 0xFF, 7});
            assertEquals(-1, client.getInputStream().read());
        }
    }

    @Test
    void closesSilentConnections() throws IOException {
        try (Socket client = new Socket()) {
            client.connect(edge.address(), 3000);
            client.setSoTimeout(5000);
            assertEquals(-1, client.getInputStream().read());
        }
    }

    private static byte[] loginStart(String name) {
        return MinecraftPackets.packet(
                0,
                out -> {
                    VarInts.writeString(out, name);
                    out.writeLong(0);
                    out.writeLong(1);
                });
    }

    private void serve() {
        while (!upstream.isClosed()) {
            try {
                Socket socket = upstream.accept();
                Thread.ofVirtual().start(() -> answer(socket));
            } catch (IOException e) {
                return;
            }
        }
    }

    private void answer(Socket socket) {
        try (socket) {
            socket.setSoTimeout(500);
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            try {
                int read;
                while ((read = socket.getInputStream().read(buffer)) > 0) {
                    all.write(buffer, 0, read);
                    if (all.size() > 2 && buffer[read - 1] == 0 && buffer[read - 2] == 1) {
                        break;
                    }
                }
            } catch (IOException timeout) {
            }
            received.add(all.toByteArray());
            socket.getOutputStream()
                    .write(
                            MinecraftPackets.statusResponse(
                                    "{\"version\":{\"name\":\"x\",\"protocol\":774},"
                                            + "\"players\":{\"online\":7,\"max\":50},"
                                            + "\"description\":{\"text\":\"hi\"}}"));
        } catch (IOException ignored) {
        }
    }
}
