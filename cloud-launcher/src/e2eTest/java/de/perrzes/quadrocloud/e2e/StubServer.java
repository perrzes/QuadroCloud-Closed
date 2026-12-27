package de.perrzes.quadrocloud.e2e;

import de.perrzes.quadrocloud.common.minecraft.Handshake;
import de.perrzes.quadrocloud.common.minecraft.MinecraftPackets;
import de.perrzes.quadrocloud.common.minecraft.VarInts;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.Reader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Properties;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class StubServer {
    private StubServer() {}

    public static void main(String[] args) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(Path.of("server.properties"))) {
            properties.load(reader);
        }
        String secret = System.getenv("PAPER_VELOCITY_SECRET");
        ServerSocket server =
                new ServerSocket(
                        Integer.parseInt(properties.getProperty("server-port")),
                        50,
                        InetAddress.getByName(properties.getProperty("server-ip")));
        Thread.ofVirtual().start(() -> accept(server, secret));
        System.out.println("Done (0.1s)! For help, type \"help\"");
        BufferedReader console =
                new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        while ((line = console.readLine()) != null && !line.equals("stop")) {
            System.out.println("echo: " + line);
        }
        System.exit(0);
    }

    private static void accept(ServerSocket server, String secret) {
        while (true) {
            try {
                Socket socket = server.accept();
                Thread.ofVirtual().start(() -> serve(socket, secret));
            } catch (IOException e) {
                return;
            }
        }
    }

    private static void serve(Socket socket, String secret) {
        try (socket) {
            socket.setSoTimeout(5000);
            InputStream in = socket.getInputStream();
            OutputStream out = socket.getOutputStream();
            Handshake handshake = Handshake.parse(MinecraftPackets.readFrame(in, 4096));
            MinecraftPackets.readFrame(in, 4096);
            if (handshake.intent() == Handshake.Intent.STATUS) {
                out.write(
                        MinecraftPackets.statusResponse(
                                "{\"version\":{\"name\":\"stub\",\"protocol\":774},"
                                        + "\"players\":{\"online\":0,\"max\":100},"
                                        + "\"description\":{\"text\":\"stub\"}}"));
                return;
            }
            out.write(
                    MinecraftPackets.packet(
                            4,
                            data -> {
                                VarInts.write(data, 1);
                                VarInts.writeString(data, "velocity:player_info");
                                data.writeByte(1);
                            }));
            String player = verify(MinecraftPackets.readFrame(in, 1 << 16), secret);
            System.out.println("forwarded " + player);
            out.write(MinecraftPackets.loginDisconnect("stub welcome " + player));
            out.flush();
        } catch (IOException | GeneralSecurityException e) {
            System.out.println("connection failed: " + e.getMessage());
        }
    }

    private static String verify(byte[] response, String secret)
            throws IOException, GeneralSecurityException {
        ByteArrayInputStream in = new ByteArrayInputStream(response);
        if (VarInts.read(in) != 2 || VarInts.read(in) != 1 || in.read() != 1) {
            throw new IOException("no forwarding data");
        }
        byte[] signature = in.readNBytes(32);
        byte[] data = in.readAllBytes();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        if (!MessageDigest.isEqual(signature, mac.doFinal(data))) {
            throw new IOException("invalid forwarding signature");
        }
        ByteArrayInputStream fields = new ByteArrayInputStream(Arrays.copyOf(data, data.length));
        VarInts.read(fields);
        String address = VarInts.readString(fields, 255);
        fields.readNBytes(16);
        return VarInts.readString(fields, 16) + " from " + address;
    }
}
