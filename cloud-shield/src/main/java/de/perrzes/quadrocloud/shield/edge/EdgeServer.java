package de.perrzes.quadrocloud.shield.edge;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import de.perrzes.quadrocloud.shield.engine.ShieldEngine;
import de.perrzes.quadrocloud.shield.settings.EdgeSettings;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.IoHandlerFactory;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.WriteBufferWaterMark;
import io.netty.channel.epoll.Epoll;
import io.netty.channel.epoll.EpollIoHandler;
import io.netty.channel.epoll.EpollServerSocketChannel;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public final class EdgeServer {
    private static final Logger LOGGER = LoggerFactory.getLogger(EdgeServer.class);

    private final EdgeSettings settings;
    private final EdgeChannelInitializer initializer;
    private final UpstreamMonitor monitor;
    private final UpstreamRegistry registry;
    private final ShieldEngine shield;
    private final BedrockRelay bedrock;
    private EventLoopGroup acceptors;
    private EventLoopGroup workers;
    private Channel serverChannel;
    private ScheduledExecutorService maintenance;

    @Inject
    EdgeServer(
            EdgeSettings settings,
            EdgeChannelInitializer initializer,
            UpstreamMonitor monitor,
            UpstreamRegistry registry,
            ShieldEngine shield,
            BedrockRelay bedrock) {
        this.settings = settings;
        this.initializer = initializer;
        this.monitor = monitor;
        this.registry = registry;
        this.shield = shield;
        this.bedrock = bedrock;
    }

    public void start() throws IOException {
        InetSocketAddress bind = NetworkAddresses.parse(settings.bind(), 25565);
        boolean epoll = Epoll.isAvailable();
        IoHandlerFactory factory = epoll ? EpollIoHandler.newFactory() : NioIoHandler.newFactory();
        acceptors = new MultiThreadIoEventLoopGroup(1, factory);
        workers = new MultiThreadIoEventLoopGroup(factory);
        ServerBootstrap bootstrap =
                new ServerBootstrap()
                        .group(acceptors, workers)
                        .channel(
                                epoll
                                        ? EpollServerSocketChannel.class
                                        : NioServerSocketChannel.class)
                        .option(ChannelOption.SO_BACKLOG, 4096)
                        .childOption(ChannelOption.TCP_NODELAY, true)
                        .childOption(
                                ChannelOption.WRITE_BUFFER_WATER_MARK,
                                new WriteBufferWaterMark(32 * 1024, 128 * 1024))
                        .childHandler(initializer);
        try {
            serverChannel = bootstrap.bind(bind).syncUninterruptibly().channel();
        } catch (Exception e) {
            stop();
            throw new IOException(
                    "Cannot bind " + NetworkAddresses.format(bind) + ": " + e.getMessage(), e);
        }
        monitor.start();
        maintenance =
                Executors.newSingleThreadScheduledExecutor(
                        Thread.ofPlatform().name("shield-maintenance").daemon().factory());
        maintenance.scheduleWithFixedDelay(shield::maintain, 10, 10, TimeUnit.SECONDS);
        LOGGER.info(
                "Edge listening on {} ({})",
                NetworkAddresses.format(address()),
                epoll ? "epoll" : "nio");
        if (settings.bedrock().enabled()) {
            try {
                bedrock.start();
            } catch (IOException e) {
                LOGGER.error("Bedrock players cannot join: {}", e.getMessage());
            }
        }
    }

    public void stop() {
        monitor.stop();
        bedrock.stop();
        if (maintenance != null) {
            maintenance.shutdownNow();
        }
        if (serverChannel != null) {
            serverChannel.close().syncUninterruptibly();
            serverChannel = null;
        }
        shutdown(acceptors);
        shutdown(workers);
        shield.persist();
    }

    public InetSocketAddress address() {
        return (InetSocketAddress) serverChannel.localAddress();
    }

    public void refreshUpstreams() {
        monitor.refresh();
    }

    public int forwardedConnections() {
        return registry.all().stream().mapToInt(Upstream::connections).sum();
    }

    public int bedrockSessions() {
        return bedrock.sessions();
    }

    private static void shutdown(EventLoopGroup group) {
        if (group != null) {
            group.shutdownGracefully(0, 2, TimeUnit.SECONDS).syncUninterruptibly();
        }
    }
}
