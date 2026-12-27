package de.perrzes.quadrocloud.shield.engine;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.shield.settings.ShieldSettings;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Singleton
public final class ConnectionLimiter {
    public enum Result {
        ACCEPTED,
        RATE_LIMITED,
        TOO_MANY,
        SUBNET_LIMITED
    }

    private static final int MAX_TRACKED = 200_000;
    private static final long IDLE_MILLIS = 600_000;
    private static final int SUBNET_BURST_SECONDS = 3;

    private static final class Slot {
        private double tokens;
        private long refilled;
        private int open;

        private Slot(long now, int burst) {
            this.tokens = burst;
            this.refilled = now;
        }

        private boolean take(long now, int perSecond, int burst) {
            tokens = Math.min(burst, tokens + (now - refilled) / 1000.0 * perSecond);
            refilled = now;
            if (tokens < 1) {
                return false;
            }
            tokens--;
            return true;
        }
    }

    private final ShieldSettings settings;
    private final Clock clock;
    private final Map<IpKey, Slot> slots = new ConcurrentHashMap<>();
    private final Map<IpKey, Slot> subnets = new ConcurrentHashMap<>();
    private final AtomicInteger total = new AtomicInteger();

    @Inject
    public ConnectionLimiter(ShieldSettings settings, Clock clock) {
        this.settings = settings;
        this.clock = clock;
    }

    public Result tryAcquire(IpKey key, boolean unlimited, boolean trusted) {
        long now = clock.millis();
        Slot slot =
                slots.computeIfAbsent(
                        key, ignored -> new Slot(now, settings.connectionBurstPerIp()));
        synchronized (slot) {
            if (!unlimited) {
                if (!slot.take(
                        now,
                        settings.connectionsPerSecondPerIp(),
                        settings.connectionBurstPerIp())) {
                    return Result.RATE_LIMITED;
                }
                if (slot.open >= settings.maxConnectionsPerIp()) {
                    return Result.TOO_MANY;
                }
                if (!trusted && !takeSubnet(key.subnet(), now)) {
                    return Result.SUBNET_LIMITED;
                }
            }
            slot.open++;
        }
        total.incrementAndGet();
        return Result.ACCEPTED;
    }

    public void release(IpKey key) {
        Slot slot = slots.get(key);
        if (slot != null) {
            synchronized (slot) {
                if (slot.open > 0) {
                    slot.open--;
                }
            }
        }
        total.decrementAndGet();
    }

    public int open() {
        return total.get();
    }

    public void prune() {
        long now = clock.millis();
        prune(slots, now);
        prune(subnets, now);
    }

    private boolean takeSubnet(IpKey key, long now) {
        int perSecond = settings.connectionsPerSecondPerSubnet();
        int burst = perSecond * SUBNET_BURST_SECONDS;
        Slot slot = subnets.computeIfAbsent(key, ignored -> new Slot(now, burst));
        synchronized (slot) {
            return slot.take(now, perSecond, burst);
        }
    }

    private static void prune(Map<IpKey, Slot> map, long now) {
        boolean crowded = map.size() > MAX_TRACKED;
        map.values()
                .removeIf(slot -> {
                    synchronized (slot) {
                        return slot.open == 0 && (crowded || now - slot.refilled > IDLE_MILLIS);
                    }
                });
    }
}
