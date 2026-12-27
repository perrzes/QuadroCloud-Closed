package de.perrzes.quadrocloud.guard;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;

class ProxyOnlyHandlerTest {
    private static final byte[] SECRET = "forwarding-test".getBytes(StandardCharsets.UTF_8);
    private static final byte[] LOGIN_HANDSHAKE = frame(bytes(0, 0xFA, 0x05, 1, 'a', 0, 1, 2));
    private static final byte[] LOGIN_START = frame(bytes(0, 4, 'A', 'l', 'e', 'x'));
    private static final byte[] DISCONNECT = frame(bytes(0, 2, '{', '}'));

    @Test
    void statusAndLegacyPingsGetNoAnswer() {
        for (byte[] request :
                new byte[][] {
                    frame(bytes(0, 0xFA, 0x05, 1, 'a', 0, 1, 1)), bytes(0xFE, 0x01, 0xFA, 0x00)
                }) {
            EmbeddedChannel channel = channel();
            channel.writeInbound(Unpooled.wrappedBuffer(request));
            assertNull(channel.readInbound());
            assertNull(channel.readOutbound());
            assertFalse(channel.isOpen());
        }
    }

    @Test
    void connectionsWithoutTheProxySignatureAreClosedSilently() throws GeneralSecurityException {
        EmbeddedChannel channel = channel();
        channel.writeInbound(Unpooled.wrappedBuffer(LOGIN_HANDSHAKE, LOGIN_START));
        discardInbound(channel);
        channel.writeInbound(Unpooled.wrappedBuffer(answer("wrong".getBytes())));
        discardInbound(channel);

        channel.writeOutbound(Unpooled.wrappedBuffer(DISCONNECT));

        assertNull(channel.readOutbound());
        assertFalse(channel.isOpen());
    }

    @Test
    void theProxyIsPassedThroughUnchanged() throws GeneralSecurityException {
        EmbeddedChannel channel = channel();
        byte[] request = concat(LOGIN_HANDSHAKE, LOGIN_START);
        for (byte value : request) {
            channel.writeInbound(Unpooled.wrappedBuffer(new byte[] {value}));
        }
        assertArrayEquals(LOGIN_HANDSHAKE, next(channel.readInbound()));
        assertArrayEquals(LOGIN_START, next(channel.readInbound()));

        byte[] answer = answer(SECRET);
        channel.writeInbound(Unpooled.wrappedBuffer(answer));
        assertArrayEquals(answer, next(channel.readInbound()));
        assertNull(channel.pipeline().get(ProxyOnlyHandler.class));

        channel.writeOutbound(Unpooled.wrappedBuffer(DISCONNECT));
        assertArrayEquals(DISCONNECT, next(channel.readOutbound()));
        assertTrue(channel.isOpen());
    }

    private static EmbeddedChannel channel() {
        return new EmbeddedChannel(new ProxyOnlyHandler(SECRET));
    }

    private static void discardInbound(EmbeddedChannel channel) {
        for (ByteBuf buffer = channel.readInbound();
                buffer != null;
                buffer = channel.readInbound()) {
            buffer.release();
        }
    }

    private static byte[] next(ByteBuf buffer) {
        byte[] content = ByteBufUtil.getBytes(buffer);
        buffer.release();
        return content;
    }

    private static byte[] answer(byte[] secret) throws GeneralSecurityException {
        byte[] data = "forwarding-data".getBytes(StandardCharsets.UTF_8);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret, "HmacSHA256"));
        return frame(concat(bytes(2, 0, 1), mac.doFinal(data), data));
    }

    private static byte[] frame(byte[] payload) {
        return concat(bytes(payload.length), payload);
    }

    private static byte[] bytes(int... values) {
        byte[] result = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = (byte) values[i];
        }
        return result;
    }

    private static byte[] concat(byte[]... parts) {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        Arrays.stream(parts).forEach(result::writeBytes);
        return result.toByteArray();
    }
}
