package de.perrzes.quadrocloud.shield.engine;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.shield.settings.ShieldSettings;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Singleton
public final class TrustRegistry {
    private final long trustMillis;
    private final Clock clock;
    private final Map<IpKey, Long> trusted = new ConcurrentHashMap<>();

    @Inject
    public TrustRegistry(ShieldSettings settings, Clock clock) {
        this.trustMillis = Duration.ofDays(settings.trustDays()).toMillis();
        this.clock = clock;
    }

    public void trust(IpKey key) {
        trusted.put(key, clock.millis() + trustMillis);
    }

    public boolean isTrusted(IpKey key) {
        Long until = trusted.get(key);
        return until != null && until > clock.millis();
    }

    public Map<IpKey, Long> snapshot() {
        return Map.copyOf(trusted);
    }

    public void restore(Map<IpKey, Long> entries) {
        trusted.putAll(entries);
    }

    public int count() {
        return trusted.size();
    }

    public void prune() {
        long now = clock.millis();
        trusted.values().removeIf(until -> until <= now);
    }
}
