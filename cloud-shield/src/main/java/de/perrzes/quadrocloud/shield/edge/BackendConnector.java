package de.perrzes.quadrocloud.shield.edge;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.epoll.EpollSocketChannel;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.timeout.IdleStateHandler;
import java.util.Iterator;
import java.util.function.Consumer;

@Singleton
final class BackendConnector {
    private static final int CONNECT_TIMEOUT_MILLIS = 3000;
    private static final int IDLE_SECONDS = 60;

    private final UpstreamRegistry registry;

    @Inject
    BackendConnector(UpstreamRegistry registry) {
        this.registry = registry;
    }

    void connect(Channel client, Consumer<Backend> onConnected, Runnable onFailure) {
        attempt(client, registry.candidates().iterator(), onConnected, onFailure);
    }

    private void attempt(
            Channel client,
            Iterator<Upstream> candidates,
            Consumer<Backend> onConnected,
            Runnable onFailure) {
        if (!candidates.hasNext()) {
            onFailure.run();
            return;
        }
        Upstream upstream = candidates.next();
        new Bootstrap()
                .group(client.eventLoop())
                .channel(
                        client instanceof EpollSocketChannel
                                ? EpollSocketChannel.class
                                : NioSocketChannel.class)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, CONNECT_TIMEOUT_MILLIS)
                .option(ChannelOption.TCP_NODELAY, true)
                .handler(
                        new ChannelInitializer<SocketChannel>() {
                            @Override
                            protected void initChannel(SocketChannel channel) {
                                channel.pipeline()
                                        .addLast(
                                                new IdleStateHandler(IDLE_SECONDS, 0, 0),
                                                new RelayHandler(client));
                            }
                        })
                .connect(upstream.address())
                .addListener(
                        (ChannelFutureListener)
                                future -> {
                                    if (future.isSuccess()) {
                                        onConnected.accept(new Backend(upstream, future.channel()));
                                    } else {
                                        upstream.markUnhealthy();
                                        attempt(client, candidates, onConnected, onFailure);
                                    }
                                });
    }
}
