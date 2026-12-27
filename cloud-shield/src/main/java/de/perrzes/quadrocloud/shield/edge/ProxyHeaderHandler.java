package de.perrzes.quadrocloud.shield.edge;

import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.haproxy.HAProxyCommand;
import io.netty.handler.codec.haproxy.HAProxyMessage;
import java.net.InetSocketAddress;

final class ProxyHeaderHandler extends SimpleChannelInboundHandler<HAProxyMessage> {
    private final ClientSessionHandler session;

    ProxyHeaderHandler(ClientSessionHandler session) {
        this.session = session;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext context, HAProxyMessage message) {
        InetSocketAddress source =
                message.command() == HAProxyCommand.PROXY && message.sourceAddress() != null
                        ? new InetSocketAddress(message.sourceAddress(), message.sourcePort())
                        : (InetSocketAddress) context.channel().remoteAddress();
        context.pipeline().remove(this);
        session.admit(context.channel(), source);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
        context.close();
    }
}
