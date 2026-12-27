package de.perrzes.quadrocloud.shield.edge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import de.perrzes.quadrocloud.shield.settings.BedrockSettings;
import de.perrzes.quadrocloud.shield.settings.EdgeMode;
import de.perrzes.quadrocloud.shield.settings.EdgeSettings;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class EdgeFilterTest {
    @Test
    void acceptsOnlyConfiguredHostnames() {
        HostnameFilter filter = new HostnameFilter(settings(List.of("play.example.net")));
        assertTrue(filter.accepts("play.example.net"));
        assertTrue(filter.accepts("Play.Example.Net."));
        assertTrue(filter.accepts("play.example.net\0FML3\0"));
        assertFalse(filter.accepts("203.0.113.5"));
        assertTrue(new HostnameFilter(settings(List.of())).accepts("203.0.113.5"));
    }

    @Test
    void closesConnectionsThatFloodData() {
        AtomicInteger floods = new AtomicInteger();
        EmbeddedChannel channel =
                new EmbeddedChannel(new FloodGuard(1024, () -> 0, floods::incrementAndGet));
        channel.writeInbound(Unpooled.wrappedBuffer(new byte[8 * 1024]));
        ByteBuf passed = channel.readInbound();
        assertEquals(8 * 1024, passed.readableBytes());
        passed.release();
        channel.writeInbound(Unpooled.wrappedBuffer(new byte[1]));
        assertFalse(channel.isOpen());
        assertEquals(1, floods.get());
    }

    private static EdgeSettings settings(List<String> hostnames) {
        return new EdgeSettings(
                EdgeMode.EMBEDDED,
                "127.0.0.1:0",
                "",
                "",
                0,
                false,
                1000,
                10,
                List.of(),
                List.of(),
                hostnames,
                new BedrockSettings(false, "127.0.0.1:0", List.of(), 1));
    }
}
