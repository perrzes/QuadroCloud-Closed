package de.perrzes.quadrocloud.common.minecraft;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ProtocolException;
import java.nio.charset.StandardCharsets;

public final class VarInts {
    private VarInts() {}

    public static int read(InputStream in) throws IOException {
        int value = 0;
        for (int i = 0; i < 5; i++) {
            int next = in.read();
            if (next < 0) {
                throw new EOFException();
            }
            value |= (next & 0x7F) << (7 * i);
            if ((next & 0x80) == 0) {
                return value;
            }
        }
        throw new ProtocolException("VarInt too long");
    }

    public static void write(OutputStream out, int value) throws IOException {
        while ((value & ~0x7F) != 0) {
            out.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.write(value);
    }

    public static String readString(InputStream in, int maxChars) throws IOException {
        int length = read(in);
        if (length < 0 || length > maxChars * 3) {
            throw new ProtocolException("String too long");
        }
        byte[] bytes = in.readNBytes(length);
        if (bytes.length != length) {
            throw new EOFException();
        }
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.length() > maxChars) {
            throw new ProtocolException("String too long");
        }
        return text;
    }

    public static void writeString(OutputStream out, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        write(out, bytes.length);
        out.write(bytes);
    }
}
