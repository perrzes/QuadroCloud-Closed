package de.perrzes.quadrocloud.common.minecraft;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;

public final class ProxyProtocolHeader {
    private static final byte[] SIGNATURE = {
        0x0D, 0x0A, 0x0D, 0x0A, 0x00, 0x0D, 0x0A, 0x51, 0x55, 0x49, 0x54, 0x0A
    };

    private ProxyProtocolHeader() {}

    public static byte[] version2(InetSocketAddress source, InetSocketAddress destination) {
        return header(source, destination, 1);
    }

    public static byte[] datagram(InetSocketAddress source, InetSocketAddress destination) {
        return header(source, destination, 2);
    }

    private static byte[] header(
            InetSocketAddress source, InetSocketAddress destination, int transport) {
        byte[] from = source.getAddress().getAddress();
        byte[] to = destination.getAddress().getAddress();
        if (from.length != to.length) {
            to = new byte[from.length];
            if (from.length == 4) {
                to[0] = 127;
            }
            to[to.length - 1] = 1;
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.write(SIGNATURE);
            out.writeByte(0x21);
            out.writeByte((from.length == 4 ? 0x10 : 0x20) | transport);
            out.writeShort(from.length * 2 + 4);
            out.write(from);
            out.write(to);
            out.writeShort(source.getPort());
            out.writeShort(destination.getPort());
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
