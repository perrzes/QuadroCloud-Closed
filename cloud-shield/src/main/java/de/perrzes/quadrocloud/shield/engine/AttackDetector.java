package de.perrzes.quadrocloud.shield.engine;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.shield.settings.AttackSettings;
import de.perrzes.quadrocloud.shield.settings.ShieldSettings;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Singleton
public final class AttackDetector {
    private static final Logger LOGGER = LoggerFactory.getLogger(AttackDetector.class);
    private static final int WINDOW_SECONDS = 3;

    private final AttackSettings settings;
    private final Clock clock;
    private final RateWindow connections = new RateWindow();
    private final RateWindow unknownLogins = new RateWindow();
    private final RateWindow admissions = new RateWindow();
    private volatile long attackUntil;
    private volatile Boolean forced;

    @Inject
    public AttackDetector(ShieldSettings settings, Clock clock) {
        this.settings = settings.attack();
        this.clock = clock;
    }

    public void recordConnection() {
        long now = clock.millis();
        connections.add(now);
        evaluate(now);
    }

    public void recordUnknownLogin() {
        long now = clock.millis();
        unknownLogins.add(now);
        evaluate(now);
    }

    public int connectionsThisSecond() {
        return connections.sum(clock.millis(), 1);
    }

    public synchronized boolean tryAdmit() {
        long now = clock.millis();
        if (admissions.sum(now, 1) >= settings.admittedPerSecond()) {
            return false;
        }
        admissions.add(now);
        return true;
    }

    public boolean isUnderAttack() {
        Boolean override = forced;
        return override != null ? override : clock.millis() < attackUntil;
    }

    public void force(Boolean mode) {
        forced = mode;
        if (mode == null) {
            attackUntil = 0;
        }
    }

    private void evaluate(long now) {
        boolean flooded =
                connections.sum(now, WINDOW_SECONDS)
                                > (long) settings.connectionsPerSecond() * WINDOW_SECONDS
                        || unknownLogins.sum(now, WINDOW_SECONDS)
                                > (long) settings.loginsPerSecond() * WINDOW_SECONDS;
        if (flooded) {
            if (now >= attackUntil) {
                LOGGER.warn(
                        "Attack detected, new players must verify for {}s",
                        settings.durationSeconds());
            }
            attackUntil = now + settings.durationSeconds() * 1000L;
        }
    }
}
