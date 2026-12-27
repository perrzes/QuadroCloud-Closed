package de.perrzes.quadrocloud.e2e;

import de.perrzes.quadrocloud.common.minecraft.MinecraftPackets;
import de.perrzes.quadrocloud.common.minecraft.VarInts;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.zip.InflaterInputStream;

public final class BotClient {
    private BotClient() {}

    public static void main(String[] args) throws IOException {
        try (Socket socket = new Socket()) {
            socket.bind(new InetSocketAddress(args[0], 0));
            socket.connect(new InetSocketAddress("127.0.0.1", Integer.parseInt(args[1])), 3000);
            socket.setSoTimeout(10_000);
            socket.getOutputStream().write(MinecraftPackets.handshake(774, "localhost", 25565, 2));
            socket.getOutputStream()
                    .write(
                            MinecraftPackets.packet(
                                    0,
                                    out -> {
                                        VarInts.writeString(out, args[2]);
                                        out.writeLong(0);
                                        out.writeLong(1);
                                    }));
            read(socket.getInputStream(), socket.getOutputStream());
        }
    }

    private static void read(InputStream in, OutputStream out) throws IOException {
        boolean compressed = false;
        boolean acknowledged = false;
        while (true) {
            byte[] frame = MinecraftPackets.readFrame(in, 1 << 21);
            ByteArrayInputStream packet = new ByteArrayInputStream(frame);
            if (compressed && VarInts.read(packet) > 0) {
                packet = new ByteArrayInputStream(new InflaterInputStream(packet).readAllBytes());
            }
            byte[] payload = packet.readAllBytes();
            String text = new String(payload, StandardCharsets.UTF_8);
            int welcome = text.indexOf("stub welcome");
            if (welcome >= 0) {
                System.out.println(text.substring(welcome).replaceAll("[^ -~].*", ""));
                return;
            }
            if (!compressed && payload[0] == 3) {
                compressed = true;
            } else if (compressed && !acknowledged && payload[0] == 2) {
                acknowledged = true;
                out.write(new byte[] {2, 0, 3});
            } else if (!compressed && payload[0] == 0) {
                System.out.println("kicked: " + text);
                return;
            }
        }
    }
}
