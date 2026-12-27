package de.perrzes.quadrocloud.common.minecraft;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;

public final class ServerListPing {
    private ServerListPing() {}

    public record Result(String json, int online, int max) {}

    public static Result ping(InetSocketAddress target, int timeoutMillis, boolean proxyProtocol)
            throws IOException {
        try (Socket socket = new Socket()) {
            socket.connect(target, timeoutMillis);
            socket.setSoTimeout(timeoutMillis);
            ByteArrayOutputStream request = new ByteArrayOutputStream();
            if (proxyProtocol) {
                request.write(
                        ProxyProtocolHeader.version2(
                                (InetSocketAddress) socket.getLocalSocketAddress(),
                                (InetSocketAddress) socket.getRemoteSocketAddress()));
            }
            request.write(
                    MinecraftPackets.handshake(
                            MinecraftPackets.DEFAULT_PROTOCOL_VERSION,
                            target.getHostString(),
                            target.getPort(),
                            1));
            request.write(MinecraftPackets.statusRequest());
            OutputStream out = socket.getOutputStream();
            out.write(request.toByteArray());
            out.flush();

            InputStream in = new BufferedInputStream(socket.getInputStream());
            ByteArrayInputStream body =
                    new ByteArrayInputStream(MinecraftPackets.readFrame(in, 1 << 21));
            if (VarInts.read(body) != 0) {
                throw new IOException("Unexpected packet");
            }
            return parse(VarInts.readString(body, 1 << 20));
        }
    }

    private static Result parse(String json) throws IOException {
        try {
            JsonObject players =
                    JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("players");
            int online = players == null ? 0 : players.get("online").getAsInt();
            int max = players == null ? 0 : players.get("max").getAsInt();
            return new Result(json, online, max);
        } catch (JsonParseException | IllegalStateException | NullPointerException e) {
            throw new IOException("Invalid status response", e);
        }
    }
}
