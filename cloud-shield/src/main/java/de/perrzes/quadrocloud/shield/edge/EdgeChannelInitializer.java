package de.perrzes.quadrocloud.shield.edge;

import com.google.inject.Inject;
import com.google.inject.Provider;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.common.net.CidrSet;
import de.perrzes.quadrocloud.shield.settings.EdgeSettings;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.haproxy.HAProxyMessageDecoder;

@Singleton
final class EdgeChannelInitializer extends ChannelInitializer<SocketChannel> {
    private final Provider<ClientSessionHandler> sessions;
    private final CidrSet trustedProxies;

    @Inject
    EdgeChannelInitializer(Provider<ClientSessionHandler> sessions, EdgeSettings settings) {
        this.sessions = sessions;
        this.trustedProxies = CidrSet.of(settings.trustedProxies());
    }

    @Override
    protected void initChannel(SocketChannel channel) {
        ClientSessionHandler session = sessions.get();
        if (trustedProxies.contains(channel.remoteAddress().getAddress())) {
            session.expectProxyHeader();
            channel.pipeline()
                    .addLast(new HAProxyMessageDecoder(), new ProxyHeaderHandler(session));
        }
        channel.pipeline().addLast(session);
    }
}
