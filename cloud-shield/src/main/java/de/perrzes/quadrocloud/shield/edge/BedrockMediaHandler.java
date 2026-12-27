package de.perrzes.quadrocloud.shield.edge;

import de.perrzes.quadrocloud.common.minecraft.ProxyProtocolHeader;
import de.perrzes.quadrocloud.shield.engine.ShieldEngine;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.DatagramPacket;
import io.netty.util.ReferenceCountUtil;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

final class BedrockMediaHandler extends SimpleChannelInboundHandler<DatagramPacket> {
    private static final int MAX_SESSIONS = 8_000;
    private static final int MAX_PACKETS_PER_SECOND = 2_000;
    private static final int MAX_QUEUED = 16;
    private static final long IDLE_MILLIS = 60_000;
    private static final int STUN_MAGIC = 0x2112A442;

    private final ShieldEngine shield;
    private final BedrockRoutes routes;
    private final Class<? extends Channel> channelType;
    private final int maxSessionsPerAddress;
    private final Map<InetSocketAddress, Session> sessions = new HashMap<>();
    private final Map<InetAddress, Integer> perAddress = new HashMap<>();
    private volatile int open;

    private final class Session {
        private final InetSocketAddress client;
        private final byte[] header;
        private final List<ByteBuf> queued = new ArrayList<>();
        private Channel backend;
        private long lastSeen;
        private long window;
        private int packets;
        private boolean closed;

        private Session(InetSocketAddress client, byte[] header) {
            this.client = client;
            this.header = header;
        }

        private void send(ByteBuf data) {
            long now = System.currentTimeMillis();
            lastSeen = now;
            if (now - window >= 1000) {
                window = now;
                packets = 0;
                routes.touch(client.getAddress());
            }
            if (++packets > MAX_PACKETS_PER_SECOND) {
                return;
            }
            ByteBuf framed =
                    Unpooled.wrappedBuffer(
                            Unpooled.wrappedBuffer(header), data.retainedDuplicate());
            if (backend != null) {
                backend.writeAndFlush(framed);
            } else if (queued.size() < MAX_QUEUED) {
                queued.add(framed);
            } else {
                framed.release();
            }
        }

        private void connected(Channel channel) {
            if (closed) {
                channel.close();
                return;
            }
            backend = channel;
            queued.forEach(channel::write);
            queued.clear();
            channel.flush();
        }

        private void close() {
            closed = true;
            queued.forEach(ByteBuf::release);
            queued.clear();
            if (backend != null) {
                backend.close();
            }
        }
    }

    BedrockMediaHandler(
            ShieldEngine shield,
            BedrockRoutes routes,
            Class<? extends Channel> channelType,
            int maxSessionsPerAddress) {
        this.shield = shield;
        this.routes = routes;
        this.channelType = channelType;
        this.maxSessionsPerAddress = maxSessionsPerAddress;
    }

    int sessions() {
        return open;
    }

    @Override
    public void channelActive(ChannelHandlerContext context) {
        context.executor().scheduleWithFixedDelay(this::expire, 10, 10, TimeUnit.SECONDS);
        context.fireChannelActive();
    }

    @Override
    public void channelInactive(ChannelHandlerContext context) {
        sessions.values().forEach(Session::close);
        sessions.clear();
        perAddress.clear();
        open = 0;
        context.fireChannelInactive();
    }

    @Override
    protected void channelRead0(ChannelHandlerContext context, DatagramPacket packet) {
        InetSocketAddress client = packet.sender();
        Session session = sessions.get(client);
        if (session == null) {
            session = open(context.channel(), client, packet.content());
            if (session == null) {
                return;
            }
        }
        session.send(packet.content());
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {}

    private Session open(Channel relay, InetSocketAddress client, ByteBuf first) {
        InetAddress address = client.getAddress();
        if (!isStunBindingRequest(first)
                || shield.isBlocked(address)
                || sessions.size() >= MAX_SESSIONS
                || perAddress.getOrDefault(address, 0) >= maxSessionsPerAddress) {
            return null;
        }
        Optional<InetSocketAddress> upstream = routes.media(address);
        if (upstream.isEmpty()) {
            return null;
        }
        Session session =
                new Session(
                        client,
                        ProxyProtocolHeader.datagram(
                                client, (InetSocketAddress) relay.localAddress()));
        session.lastSeen = System.currentTimeMillis();
        sessions.put(client, session);
        perAddress.merge(address, 1, Integer::sum);
        open = sessions.size();
        new Bootstrap()
                .group(relay.eventLoop())
                .channel(channelType)
                .handler(replies(relay, client))
                .connect(upstream.get())
                .addListener(future -> {
                    if (future.isSuccess()) {
                        session.connected(((io.netty.channel.ChannelFuture) future).channel());
                    }
                });
        return session;
    }

    private static ChannelInboundHandlerAdapter replies(Channel relay, InetSocketAddress client) {
        return new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext context, Object message) {
                if (message instanceof DatagramPacket reply) {
                    relay.writeAndFlush(new DatagramPacket(reply.content(), client));
                } else {
                    ReferenceCountUtil.release(message);
                }
            }

            @Override
            public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {}
        };
    }

    private void expire() {
        long now = System.currentTimeMillis();
        sessions.values()
                .removeIf(session -> {
                    if (now - session.lastSeen <= IDLE_MILLIS) {
                        return false;
                    }
                    session.close();
                    perAddress.computeIfPresent(
                            session.client.getAddress(),
                            (key, count) -> count > 1 ? count - 1 : null);
                    return true;
                });
        open = sessions.size();
        routes.prune();
    }

    private static boolean isStunBindingRequest(ByteBuf data) {
        int start = data.readerIndex();
        return data.readableBytes() >= 20
                && data.getUnsignedShort(start) == 0x0001
                && data.getInt(start + 4) == STUN_MAGIC;
    }
}
