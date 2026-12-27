package de.perrzes.quadrocloud.shield.engine;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.common.net.NetworkAddresses;
import de.perrzes.quadrocloud.shield.settings.ShieldSettings;
import java.net.UnknownHostException;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public final class BanRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger(BanRegistry.class);
    private static final long STRIKE_MEMORY_MILLIS = 60_000;
    private static final long MAX_BAN_SECONDS = 86_400;

    private record Strikes(int points, long since) {}

    private final ShieldSettings settings;
    private final Clock clock;
    private final Map<IpKey, Long> bans = new ConcurrentHashMap<>();
    private final Map<IpKey, Integer> offences = new ConcurrentHashMap<>();
    private final Map<IpKey, Strikes> strikes = new ConcurrentHashMap<>();

    @Inject
    public BanRegistry(ShieldSettings settings, Clock clock) {
        this.settings = settings;
        this.clock = clock;
    }

    public boolean isBanned(IpKey key) {
        Long until = bans.get(key);
        return until != null && until > clock.millis();
    }

    public void ban(IpKey key, long seconds) {
        bans.put(key, clock.millis() + seconds * 1000);
    }

    public boolean unban(IpKey key) {
        offences.remove(key);
        strikes.remove(key);
        return bans.remove(key) != null;
    }

    public void strike(IpKey key, int weight, String reason) {
        long now = clock.millis();
        Strikes current =
                strikes.merge(
                        key,
                        new Strikes(weight, now),
                        (old, added) ->
                                now - old.since() > STRIKE_MEMORY_MILLIS
                                        ? added
                                        : new Strikes(old.points() + weight, old.since()));
        if (current.points() < settings.strikesForBan()) {
            return;
        }
        strikes.remove(key);
        int previous = offences.merge(key, 1, Integer::sum) - 1;
        long seconds =
                Math.min(MAX_BAN_SECONDS, (long) settings.banSeconds() << Math.min(previous, 8));
        ban(key, seconds);
        LOGGER.warn("Banned {} for {}s ({})", display(key), seconds, reason);
    }

    public Map<IpKey, Long> snapshot() {
        return Map.copyOf(bans);
    }

    public void restore(Map<IpKey, Long> entries) {
        bans.putAll(entries);
    }

    public int count() {
        long now = clock.millis();
        return (int) bans.values().stream().filter(until -> until > now).count();
    }

    public void prune() {
        long now = clock.millis();
        bans.values().removeIf(until -> until <= now);
        strikes.values().removeIf(entry -> now - entry.since() > STRIKE_MEMORY_MILLIS);
    }

    private String display(IpKey key) {
        if (!settings.maskAddresses()) {
            return key.toString();
        }
        try {
            return NetworkAddresses.mask(
                    NetworkAddresses.literal(key.toString().replace("/64", "")));
        } catch (UnknownHostException e) {
            return "?";
        }
    }
}
