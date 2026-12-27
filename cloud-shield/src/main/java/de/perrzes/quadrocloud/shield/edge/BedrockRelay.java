package de.perrzes.quadrocloud.shield.edge;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import de.perrzes.quadrocloud.shield.engine.ShieldEngine;
import de.perrzes.quadrocloud.shield.settings.BedrockSettings;
import de.perrzes.quadrocloud.shield.settings.EdgeSettings;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.IoHandlerFactory;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.epoll.Epoll;
import io.netty.channel.epoll.EpollDatagramChannel;
import io.netty.channel.epoll.EpollIoHandler;
import io.netty.channel.epoll.EpollServerSocketChannel;
import io.netty.channel.epoll.EpollSocketChannel;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
final class BedrockRelay {
    private static final Logger LOGGER = LoggerFactory.getLogger(BedrockRelay.class);
    private static final int SOCKET_BUFFER = 4 * 1024 * 1024;

    private final BedrockSettings settings;
    private final ShieldEngine shield;
    private final BedrockRoutes routes;
    private EventLoopGroup group;
    private BedrockMediaHandler media;
    private Channel signaling;
    private Channel datagrams;

    @Inject
    BedrockRelay(EdgeSettings settings, ShieldEngine shield, BedrockRoutes routes) {
        this.settings = settings.bedrock();
        this.shield = shield;
        this.routes = routes;
    }

    void start() throws IOException {
        InetSocketAddress bind = NetworkAddresses.parse(settings.bind(), 19132);
        boolean epoll = Epoll.isAvailable();
        IoHandlerFactory factory = epoll ? EpollIoHandler.newFactory() : NioIoHandler.newFactory();
        group = new MultiThreadIoEventLoopGroup(1, factory);
        Class<? extends Channel> datagramType =
                epoll ? EpollDatagramChannel.class : NioDatagramChannel.class;
        Class<? extends Channel> socketType =
                epoll ? EpollSocketChannel.class : NioSocketChannel.class;
        media = new BedrockMediaHandler(shield, routes, datagramType, settings.maxSessionsPerIp());
        try {
            signaling =
                    new ServerBootstrap()
                            .group(group)
                            .channel(
                                    epoll
                                            ? EpollServerSocketChannel.class
                                            : NioServerSocketChannel.class)
                            .childOption(ChannelOption.TCP_NODELAY, true)
                            .childHandler(
                                    new ChannelInitializer<SocketChannel>() {
                                        @Override
                                        protected void initChannel(SocketChannel channel) {
                                            channel.pipeline()
                                                    .addLast(
                                                            new BedrockSignalingHandler(
                                                                    shield, routes, socketType));
                                        }
                                    })
                            .bind(bind)
                            .syncUninterruptibly()
                            .channel();
            datagrams =
                    new Bootstrap()
                            .group(group)
                            .channel(datagramType)
                            .option(ChannelOption.SO_RCVBUF, SOCKET_BUFFER)
                            .option(ChannelOption.SO_SNDBUF, SOCKET_BUFFER)
                            .handler(media)
                            .bind(bind)
                            .syncUninterruptibly()
                            .channel();
        } catch (Exception e) {
            stop();
            throw new IOException(
                    "Cannot bind " + NetworkAddresses.format(bind) + ": " + e.getMessage(), e);
        }
        LOGGER.info("Bedrock relay listening on {} (TCP and UDP)", NetworkAddresses.format(bind));
    }

    void stop() {
        if (signaling != null) {
            signaling.close().syncUninterruptibly();
            signaling = null;
        }
        if (datagrams != null) {
            datagrams.close().syncUninterruptibly();
            datagrams = null;
        }
        if (group != null) {
            group.shutdownGracefully(0, 2, TimeUnit.SECONDS).syncUninterruptibly();
            group = null;
        }
    }

    int sessions() {
        return media == null ? 0 : media.sessions();
    }
}
