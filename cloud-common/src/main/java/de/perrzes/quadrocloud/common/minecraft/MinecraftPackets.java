package de.perrzes.quadrocloud.common.minecraft;

import com.google.gson.JsonObject;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.ProtocolException;

public final class MinecraftPackets {
    public static final int DEFAULT_PROTOCOL_VERSION = 774;

    private MinecraftPackets() {}

    @FunctionalInterface
    public interface Body {
        void write(DataOutputStream out) throws IOException;
    }

    public static byte[] packet(int id, Body body) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            VarInts.write(out, id);
            body.write(out);
            return frame(bytes.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static byte[] frame(byte[] payload) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream(payload.length + 5);
            VarInts.write(out, payload.length);
            out.write(payload);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static byte[] readFrame(InputStream in, int maxLength) throws IOException {
        int length = VarInts.read(in);
        if (length < 1 || length > maxLength) {
            throw new ProtocolException("Invalid packet length " + length);
        }
        byte[] payload = in.readNBytes(length);
        if (payload.length != length) {
            throw new EOFException();
        }
        return payload;
    }

    public static byte[] handshake(int protocolVersion, String host, int port, int nextState) {
        return packet(
                0,
                out -> {
                    VarInts.write(out, protocolVersion);
                    VarInts.writeString(out, host);
                    out.writeShort(port);
                    VarInts.write(out, nextState);
                });
    }

    public static byte[] statusRequest() {
        return packet(0, out -> {});
    }

    public static byte[] statusResponse(String json) {
        return packet(0, out -> VarInts.writeString(out, json));
    }

    public static byte[] loginDisconnect(String message) {
        JsonObject component = new JsonObject();
        component.addProperty("text", message);
        component.addProperty("color", "red");
        return packet(0, out -> VarInts.writeString(out, component.toString()));
    }

    public static String loginName(byte[] payload) throws IOException {
        ByteArrayInputStream in = new ByteArrayInputStream(payload);
        if (VarInts.read(in) != 0) {
            throw new ProtocolException("Not a login start packet");
        }
        return VarInts.readString(in, 16);
    }
}
