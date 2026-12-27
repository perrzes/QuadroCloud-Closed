package de.perrzes.quadrocloud.shield.edge;

import com.google.inject.Inject;
import de.perrzes.quadrocloud.common.minecraft.Handshake;
import de.perrzes.quadrocloud.common.minecraft.MinecraftPackets;
import de.perrzes.quadrocloud.common.minecraft.ProxyProtocolHeader;
import de.perrzes.quadrocloud.shield.engine.Decision;
import de.perrzes.quadrocloud.shield.engine.ShieldEngine;
import de.perrzes.quadrocloud.shield.settings.EdgeSettings;
import de.perrzes.quadrocloud.shield.settings.ShieldSettings;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOption;
import io.netty.handler.codec.ByteToMessageDecoder;
import io.netty.handler.timeout.IdleStateHandler;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

final class ClientSessionHandler extends ByteToMessageDecoder {
    private static final int MAX_HANDSHAKE_BYTES = 1024;
    private static final int MAX_LOGIN_BYTES = 8192;
    private static final int LEGACY_PING = 0xFE;
    private static final byte[] HTTP_GET = {'G', 'E', 'T', ' '};

    private enum Phase {
        HANDSHAKE,
        STATUS,
        LOGIN,
        FORWARDING,
        CLOSED
    }

    private final ShieldEngine shield;
    private final StatusResponder statusResponder;
    private final BackendConnector connector;
    private final EdgeSettings edgeSettings;
    private final ShieldSettings shieldSettings;
    private final Clock clock;
    private final PackDownloads downloads;
    private final HostnameFilter hostnames;

    private Phase phase = Phase.HANDSHAKE;
    private boolean awaitingProxyHeader;
    private boolean admitted;
    private boolean played;
    private boolean statusSent;
    private boolean wrongAddress;
    private long startedAt;
    private InetSocketAddress origin;
    private Handshake handshake;
    private byte[] handshakeFrame;
    private ScheduledFuture<?> deadline;

    @Inject
    ClientSessionHandler(
            ShieldEngine shield,
            StatusResponder statusResponder,
            BackendConnector connector,
            EdgeSettings edgeSettings,
            ShieldSettings shieldSettings,
            Clock clock,
            PackDownloads downloads,
            HostnameFilter hostnames) {
        this.hostnames = hostnames;
        this.shield = shield;
        this.statusResponder = statusResponder;
        this.connector = connector;
        this.edgeSettings = edgeSettings;
        this.shieldSettings = shieldSettings;
        this.clock = clock;
        this.downloads = downloads;
    }

    void expectProxyHeader() {
        awaitingProxyHeader = true;
    }

    void admit(Channel channel, InetSocketAddress address) {
        origin = address;
        if (!shield.onConnect(address.getAddress()).allowed()) {
            phase = Phase.CLOSED;
            channel.config().setOption(ChannelOption.SO_LINGER, 0);
            channel.close();
            return;
        }
        admitted = true;
        channel.closeFuture()
                .addListener(future ->
                        shield.onClose(
                                address.getAddress(),
                                Duration.ofMillis(clock.millis() - startedAt),
                                played));
    }

    @Override
    public void channelActive(ChannelHandlerContext context) throws Exception {
        startedAt = clock.millis();
        deadline =
                context.executor()
                        .schedule(
                                () -> expire(context),
                                edgeSettings.handshakeTimeoutMillis(),
                                TimeUnit.MILLISECONDS);
        if (!awaitingProxyHeader) {
            admit(context.channel(), (InetSocketAddress) context.channel().remoteAddress());
        }
        super.channelActive(context);
    }

    @Override
    public void channelInactive(ChannelHandlerContext context) throws Exception {
        cancelDeadline();
        super.channelInactive(context);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
        if (admitted && cause instanceof ProtocolViolationException) {
            shield.strike(origin.getAddress(), "malformed packet");
        }
        phase = Phase.CLOSED;
        context.close();
    }

    @Override
    protected void decode(ChannelHandlerContext context, ByteBuf in, List<Object> out) {
        if (origin == null) {
            return;
        }
        switch (phase) {
            case HANDSHAKE -> readHandshake(context, in);
            case STATUS -> readStatus(context, in);
            case LOGIN -> readLogin(context, in);
            case CLOSED -> in.skipBytes(in.readableBytes());
            case FORWARDING -> {}
        }
    }

    private void readHandshake(ChannelHandlerContext context, ByteBuf in) {
        if (in.getUnsignedByte(in.readerIndex()) == LEGACY_PING) {
            close(context, in);
            return;
        }
        if (in.getByte(in.readerIndex()) == 'G') {
            if (in.readableBytes() < HTTP_GET.length) {
                return;
            }
            if (ByteBufUtil.equals(
                    in.slice(in.readerIndex(), HTTP_GET.length),
                    Unpooled.wrappedBuffer(HTTP_GET))) {
                phase = Phase.FORWARDING;
                cancelDeadline();
                downloads.serve(context, origin.getAddress());
                context.pipeline().remove(this);
                return;
            }
        }
        byte[] frame = readFrame(in, MAX_HANDSHAKE_BYTES);
        if (frame == null) {
            return;
        }
        try {
            handshake = Handshake.parse(frame);
        } catch (IOException e) {
            throw new ProtocolViolationException("Malformed handshake");
        }
        handshakeFrame = frame;
        wrongAddress =
                !hostnames.accepts(handshake.address())
                        && !shield.isAllowListed(origin.getAddress());
        if (wrongAddress && handshake.intent() == Handshake.Intent.STATUS) {
            close(context, in);
            return;
        }
        switch (handshake.intent()) {
            case STATUS -> phase = Phase.STATUS;
            case LOGIN -> phase = Phase.LOGIN;
            case TRANSFER -> {
                if (edgeSettings.acceptTransfers()) {
                    phase = Phase.LOGIN;
                } else {
                    close(context, in);
                }
            }
        }
    }

    private void readStatus(ChannelHandlerContext context, ByteBuf in) {
        byte[] frame = readFrame(in, 16);
        if (frame == null) {
            return;
        }
        if (frame.length == 1 && frame[0] == 0 && !statusSent) {
            statusSent = true;
            String json = statusResponder.statusJson(handshake.protocolVersion());
            context.writeAndFlush(Unpooled.wrappedBuffer(MinecraftPackets.statusResponse(json)));
        } else if (frame.length == 9 && frame[0] == 1) {
            phase = Phase.CLOSED;
            context.writeAndFlush(Unpooled.wrappedBuffer(MinecraftPackets.frame(frame)))
                    .addListener(ChannelFutureListener.CLOSE);
        } else {
            throw new ProtocolViolationException("Unexpected status packet");
        }
    }

    private void readLogin(ChannelHandlerContext context, ByteBuf in) {
        byte[] frame = readFrame(in, MAX_LOGIN_BYTES);
        if (frame == null) {
            return;
        }
        String name;
        try {
            name = MinecraftPackets.loginName(frame);
        } catch (IOException e) {
            throw new ProtocolViolationException("Malformed login start");
        }
        if (wrongAddress) {
            kick(context, shieldSettings.messages().wrongAddress());
            return;
        }
        Decision decision = shield.onLogin(origin.getAddress(), name);
        if (!decision.allowed()) {
            kick(context, decision.message());
            return;
        }
        phase = Phase.FORWARDING;
        context.channel().config().setAutoRead(false);
        connector.connect(
                context.channel(),
                backend -> forward(context, backend, frame),
                () -> kick(context, shieldSettings.messages().starting()));
    }

    private void forward(ChannelHandlerContext context, Backend backend, byte[] loginFrame) {
        Channel client = context.channel();
        if (!client.isActive()) {
            backend.channel().close();
            return;
        }
        cancelDeadline();
        backend.upstream().connectionOpened();
        backend.channel()
                .closeFuture()
                .addListener(future -> backend.upstream().connectionClosed());
        backend.channel()
                .writeAndFlush(
                        Unpooled.wrappedBuffer(
                                ProxyProtocolHeader.version2(
                                        origin, (InetSocketAddress) client.localAddress()),
                                MinecraftPackets.frame(handshakeFrame),
                                MinecraftPackets.frame(loginFrame)));
        played = true;
        context.pipeline().addLast(new IdleStateHandler(edgeSettings.idleTimeoutSeconds(), 0, 0));
        long bytesPerSecond = shieldSettings.clientKilobytesPerSecond() * 1024L;
        if (bytesPerSecond > 0) {
            context.pipeline()
                    .addLast(
                            new FloodGuard(
                                    bytesPerSecond,
                                    System::nanoTime,
                                    () -> shield.strike(origin.getAddress(), "data flood")));
        }
        context.pipeline().addLast(new RelayHandler(backend.channel()));
        context.pipeline().remove(this);
        client.config().setAutoRead(true);
    }

    private void kick(ChannelHandlerContext context, String message) {
        phase = Phase.CLOSED;
        context.writeAndFlush(Unpooled.wrappedBuffer(MinecraftPackets.loginDisconnect(message)))
                .addListener(ChannelFutureListener.CLOSE);
    }

    private void close(ChannelHandlerContext context, ByteBuf in) {
        phase = Phase.CLOSED;
        in.skipBytes(in.readableBytes());
        context.close();
    }

    private void expire(ChannelHandlerContext context) {
        if (phase == Phase.FORWARDING || !context.channel().isActive()) {
            return;
        }
        if (admitted && (phase == Phase.HANDSHAKE || phase == Phase.LOGIN)) {
            shield.strike(origin.getAddress(), "handshake timeout");
        }
        context.close();
    }

    private void cancelDeadline() {
        if (deadline != null) {
            deadline.cancel(false);
        }
    }

    private static byte[] readFrame(ByteBuf in, int maxLength) {
        in.markReaderIndex();
        int length = 0;
        for (int i = 0; i < 3; i++) {
            if (!in.isReadable()) {
                break;
            }
            byte next = in.readByte();
            length |= (next & 0x7F) << (7 * i);
            if ((next & 0x80) == 0) {
                if (length < 1 || length > maxLength) {
                    throw new ProtocolViolationException("Invalid packet length " + length);
                }
                if (in.readableBytes() < length) {
                    break;
                }
                byte[] payload = new byte[length];
                in.readBytes(payload);
                return payload;
            }
            if (i == 2) {
                throw new ProtocolViolationException("Packet length too large");
            }
        }
        in.resetReaderIndex();
        return null;
    }
}
