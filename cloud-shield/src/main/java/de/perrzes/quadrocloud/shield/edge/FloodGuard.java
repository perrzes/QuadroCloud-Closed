package de.perrzes.quadrocloud.shield.edge;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.util.ReferenceCountUtil;
import java.util.function.LongSupplier;

final class FloodGuard extends ChannelInboundHandlerAdapter {
    private static final int BURST_SECONDS = 8;

    private final long bytesPerSecond;
    private final long burst;
    private final LongSupplier nanos;
    private final Runnable onFlood;
    private double available;
    private long refilled;
    private boolean tripped;

    FloodGuard(long bytesPerSecond, LongSupplier nanos, Runnable onFlood) {
        this.bytesPerSecond = bytesPerSecond;
        this.burst = bytesPerSecond * BURST_SECONDS;
        this.nanos = nanos;
        this.onFlood = onFlood;
        this.available = burst;
        this.refilled = nanos.getAsLong();
    }

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) {
        if (!tripped && message instanceof ByteBuf data && !admit(data.readableBytes())) {
            tripped = true;
            context.close();
            onFlood.run();
        }
        if (tripped) {
            ReferenceCountUtil.release(message);
        } else {
            context.fireChannelRead(message);
        }
    }

    private boolean admit(int bytes) {
        long now = nanos.getAsLong();
        available = Math.min(burst, available + (now - refilled) / 1e9 * bytesPerSecond);
        refilled = now;
        available -= bytes;
        return available >= 0;
    }
}
