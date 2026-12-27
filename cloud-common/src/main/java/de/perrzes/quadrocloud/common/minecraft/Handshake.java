package de.perrzes.quadrocloud.common.minecraft;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.ProtocolException;

public record Handshake(int protocolVersion, String address, int port, Intent intent) {
    public enum Intent {
        STATUS,
        LOGIN,
        TRANSFER
    }

    public static Handshake parse(byte[] payload) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload));
        if (VarInts.read(in) != 0) {
            throw new ProtocolException("Not a handshake");
        }
        int protocolVersion = VarInts.read(in);
        String address = VarInts.readString(in, 512);
        int port = in.readUnsignedShort();
        int next = VarInts.read(in);
        if (in.available() != 0 || next < 1 || next > 3) {
            throw new ProtocolException("Malformed handshake");
        }
        return new Handshake(protocolVersion, address, port, Intent.values()[next - 1]);
    }
}
