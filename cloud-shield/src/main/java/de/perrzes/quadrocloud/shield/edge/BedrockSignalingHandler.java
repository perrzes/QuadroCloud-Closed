package de.perrzes.quadrocloud.shield.edge;

import de.perrzes.quadrocloud.common.minecraft.ProxyProtocolHeader;
import de.perrzes.quadrocloud.shield.engine.ShieldEngine;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.IdleStateHandler;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Optional;

final class BedrockSignalingHandler extends ChannelInboundHandlerAdapter {
    private static final int MAX_REQUEST_BYTES = 128 * 1024;
    private static final int IDLE_SECONDS = 30;

    private final ShieldEngine shield;
    private final BedrockRoutes routes;
    private final Class<? extends Channel> channelType;
    private int received;

    BedrockSignalingHandler(
            ShieldEngine shield, BedrockRoutes routes, Class<? extends Channel> channelType) {
        this.shield = shield;
        this.routes = routes;
        this.channelType = channelType;
    }

    @Override
    public void channelActive(ChannelHandlerContext context) {
        Channel client = context.channel();
        InetSocketAddress origin = (InetSocketAddress) client.remoteAddress();
        if (!shield.onConnect(origin.getAddress()).allowed()) {
            client.config().setOption(ChannelOption.SO_LINGER, 0);
            client.close();
            return;
        }
        long opened = System.currentTimeMillis();
        client.closeFuture()
                .addListener(future ->
                        shield.onClose(
                                origin.getAddress(),
                                Duration.ofMillis(System.currentTimeMillis() - opened),
                                false));
        Optional<InetSocketAddress> upstream = routes.signal(origin.getAddress());
        if (upstream.isEmpty()) {
            client.close();
            return;
        }
        client.config().setAutoRead(false);
        connect(context, origin, upstream.get());
    }

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) {
        if (message instanceof ByteBuf data) {
            received += data.readableBytes();
            if (received > MAX_REQUEST_BYTES) {
                data.release();
                context.close();
                return;
            }
        }
        context.fireChannelRead(message);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
        context.close();
    }

    private void connect(
            ChannelHandlerContext context, InetSocketAddress origin, InetSocketAddress upstream) {
        Channel client = context.channel();
        new Bootstrap()
                .group(client.eventLoop())
                .channel(channelType)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 3000)
                .handler(
                        new ChannelInitializer<>() {
                            @Override
                            protected void initChannel(Channel backend) {
                                backend.pipeline()
                                        .addLast(
                                                new IdleStateHandler(IDLE_SECONDS, 0, 0),
                                                new RelayHandler(client));
                            }
                        })
                .connect(upstream)
                .addListener(
                        (ChannelFutureListener)
                                future -> {
                                    if (!future.isSuccess() || !client.isActive()) {
                                        future.channel().close();
                                        client.close();
                                        return;
                                    }
                                    Channel backend = future.channel();
                                    backend.writeAndFlush(
                                            Unpooled.wrappedBuffer(
                                                    ProxyProtocolHeader.version2(
                                                            origin,
                                                            (InetSocketAddress)
                                                                    client.localAddress())));
                                    context.pipeline()
                                            .addLast(
                                                    new IdleStateHandler(IDLE_SECONDS, 0, 0),
                                                    new RelayHandler(backend));
                                    client.config().setAutoRead(true);
                                });
    }
}
