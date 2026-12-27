package de.perrzes.quadrocloud.shield;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.inject.Guice;
import com.google.inject.util.Modules;
import de.perrzes.quadrocloud.common.inject.CommonModule;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import de.perrzes.quadrocloud.shield.edge.UpstreamSource;
import de.perrzes.quadrocloud.shield.engine.ShieldEngine;
import de.perrzes.quadrocloud.shield.settings.EdgeSettings;
import de.perrzes.quadrocloud.shield.settings.ShieldSettings;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShieldEngineTest {
    private static final class MutableClock extends Clock {
        private long millis = 1_000_000;

        @Override
        public long millis() {
            return millis;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private final MutableClock clock = new MutableClock();
    private ShieldEngine shield;
    private Path data;

    @BeforeEach
    void setUp(@TempDir Path home) {
        data = home.resolve("data");
        shield =
                Guice.createInjector(
                                Modules.override(
                                                new CommonModule(home),
                                                new ShieldModule(
                                                        ShieldSettings.defaults(),
                                                        EdgeSettings.defaults()))
                                        .with(binder -> {
                                            binder.bind(Clock.class).toInstance(clock);
                                            binder.bind(UpstreamSource.class).toInstance(List::of);
                                        }))
                        .getInstance(ShieldEngine.class);
    }

    @Test
    void floodingAddressIsBannedWithoutAffectingOthers() throws IOException {
        InetAddress attacker = NetworkAddresses.literal("198.51.100.7");
        for (int i = 0; i < 200; i++) {
            if (shield.onConnect(attacker).allowed()) {
                shield.onClose(attacker, Duration.ZERO, false);
            }
        }
        assertFalse(shield.onConnect(attacker).allowed());
        assertFalse(shield.isUnderAttack());
        assertTrue(shield.onConnect(NetworkAddresses.literal("203.0.113.9")).allowed());
    }

    @Test
    void floodingSubnetIsLimited() throws IOException {
        for (int i = 1; i <= 120; i++) {
            InetAddress bot = NetworkAddresses.literal("192.0.2." + i);
            assertTrue(shield.onConnect(bot).allowed());
            shield.onClose(bot, Duration.ZERO, false);
        }
        assertFalse(shield.onConnect(NetworkAddresses.literal("192.0.2.200")).allowed());
        assertTrue(shield.onConnect(NetworkAddresses.literal("203.0.113.9")).allowed());
    }

    @Test
    void manyNamesFromOneAddressAreKicked() throws IOException {
        InetAddress address = NetworkAddresses.literal("198.51.100.10");
        for (int i = 0; i < 6; i++) {
            assertTrue(shield.onLogin(address, "Player" + i).allowed());
        }
        assertFalse(shield.onLogin(address, "Player6").allowed());
        assertTrue(shield.onLogin(address, "Player0").allowed());
    }

    @Test
    void blockListIsReloaded() throws IOException {
        InetAddress address = NetworkAddresses.literal("198.51.100.11");
        assertTrue(shield.onConnect(address).allowed());
        Files.createDirectories(data);
        Files.writeString(data.resolve("blocklist.txt"), "198.51.100.0/24\n");
        shield.maintain();
        assertFalse(shield.onConnect(address).allowed());
    }

    @Test
    void manualBanExpiresAndCanBeLifted() throws IOException {
        InetAddress address = NetworkAddresses.literal("198.51.100.8");
        shield.ban(address, Duration.ofSeconds(60));
        assertFalse(shield.onConnect(address).allowed());
        clock.millis += 61_000;
        assertTrue(shield.onConnect(address).allowed());
        shield.ban(address, Duration.ofSeconds(60));
        assertTrue(shield.unban(address));
    }

    @Test
    void invalidNamesAreKicked() throws IOException {
        InetAddress address = NetworkAddresses.literal("198.51.100.9");
        assertFalse(shield.onLogin(address, "bad name!").allowed());
    }
}
