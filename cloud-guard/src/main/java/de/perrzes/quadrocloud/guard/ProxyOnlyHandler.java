package de.perrzes.quadrocloud.guard;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.util.ReferenceCountUtil;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

final class ProxyOnlyHandler extends ChannelDuplexHandler {
    private static final String ALGORITHM = "HmacSHA256";
    private static final int SIGNATURE_BYTES = 32;
    private static final int MAX_FRAME = 1 << 20;
    private static final int INCOMPLETE = Integer.MIN_VALUE;
    private static final int LEGACY_PING = 0xFE;
    private static final int HANDSHAKE_PACKET = 0;
    private static final int LOGIN_DISCONNECT = 0;
    private static final int LOGIN_ANSWER = 2;
    private static final int LOGIN_INTENT = 2;
    private static final int TRANSFER_INTENT = 3;

    private enum Phase {
        HANDSHAKE,
        LOGIN,
        VERIFIED,
        REFUSED
    }

    private final SecretKeySpec secret;
    private ByteBuf pending;
    private Phase phase = Phase.HANDSHAKE;

    ProxyOnlyHandler(byte[] secret) {
        this.secret = new SecretKeySpec(secret, ALGORITHM);
    }

    @Override
    public void handlerAdded(ChannelHandlerContext context) {
        pending = context.alloc().buffer();
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext context) {
        pending.release();
    }

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) {
        if (!(message instanceof ByteBuf data) || phase == Phase.VERIFIED) {
            context.fireChannelRead(message);
            return;
        }
        if (phase == Phase.REFUSED) {
            data.release();
            return;
        }
        pending.writeBytes(data);
        data.release();
        try {
            forwardFrames(context);
        } catch (IndexOutOfBoundsException | IllegalArgumentException e) {
            refuse(context);
        }
    }

    @Override
    public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) {
        if (phase != Phase.VERIFIED && message instanceof ByteBuf data && isDisconnect(data)) {
            ReferenceCountUtil.release(message);
            promise.trySuccess();
            refuse(context);
            return;
        }
        context.write(message, promise);
    }

    private void forwardFrames(ChannelHandlerContext context) {
        while (phase == Phase.HANDSHAKE || phase == Phase.LOGIN) {
            if (phase == Phase.HANDSHAKE && isLegacyPing(pending)) {
                refuse(context);
                return;
            }
            int start = pending.readerIndex();
            int length = readVarInt(pending);
            if (length != INCOMPLETE && (length <= 0 || length > MAX_FRAME)) {
                refuse(context);
                return;
            }
            if (length == INCOMPLETE || pending.readableBytes() < length) {
                pending.readerIndex(start);
                pending.discardSomeReadBytes();
                return;
            }
            if (!accept(pending.readSlice(length))) {
                refuse(context);
                return;
            }
            context.fireChannelRead(pending.copy(start, pending.readerIndex() - start));
        }
        if (phase == Phase.VERIFIED) {
            if (pending.isReadable()) {
                context.fireChannelRead(pending.readBytes(pending.readableBytes()));
            }
            context.pipeline().remove(this);
        }
    }

    private boolean accept(ByteBuf frame) {
        int id = readVarInt(frame);
        if (phase == Phase.HANDSHAKE) {
            if (id != HANDSHAKE_PACKET) {
                return false;
            }
            readVarInt(frame);
            frame.skipBytes(readVarInt(frame));
            frame.skipBytes(Short.BYTES);
            int intent = readVarInt(frame);
            phase = Phase.LOGIN;
            return intent == LOGIN_INTENT || intent == TRANSFER_INTENT;
        }
        if (id == LOGIN_ANSWER) {
            readVarInt(frame);
            if (frame.readBoolean() && signedByProxy(frame)) {
                phase = Phase.VERIFIED;
            }
        }
        return true;
    }

    private boolean signedByProxy(ByteBuf payload) {
        if (payload.readableBytes() < SIGNATURE_BYTES) {
            return false;
        }
        byte[] signature = new byte[SIGNATURE_BYTES];
        payload.readBytes(signature);
        byte[] data = new byte[payload.readableBytes()];
        payload.readBytes(data);
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(secret);
            return MessageDigest.isEqual(signature, mac.doFinal(data));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }

    private void refuse(ChannelHandlerContext context) {
        phase = Phase.REFUSED;
        context.close();
    }

    private static boolean isLegacyPing(ByteBuf in) {
        int start = in.readerIndex();
        int readable = in.readableBytes();
        return readable >= 2
                && in.getUnsignedByte(start) == LEGACY_PING
                && in.getUnsignedByte(start + 1) == 1
                && (readable == 2 || in.getUnsignedByte(start + 2) == 0xFA);
    }

    private static boolean isDisconnect(ByteBuf data) {
        ByteBuf view = data.duplicate();
        int length = readVarInt(view);
        return length > 0
                && view.isReadable()
                && view.getByte(view.readerIndex()) == LOGIN_DISCONNECT;
    }

    private static int readVarInt(ByteBuf in) {
        int value = 0;
        for (int shift = 0; shift < 35; shift += 7) {
            if (!in.isReadable()) {
                return INCOMPLETE;
            }
            byte next = in.readByte();
            value |= (next & 0x7F) << shift;
            if (next >= 0) {
                return value;
            }
        }
        throw new IllegalArgumentException("VarInt too long");
    }
}
