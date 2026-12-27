package de.perrzes.quadrocloud.shield.engine;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import de.perrzes.quadrocloud.shield.settings.MessageSettings;
import de.perrzes.quadrocloud.shield.settings.ShieldSettings;
import java.time.Clock;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

@Singleton
public final class LoginGuard {
    private static final long VERIFIED_MILLIS = 600_000;
    private static final long IDLE_MILLIS = 600_000;
    private static final long NAME_MEMORY_MILLIS = 600_000;

    private static final class Attempts {
        private final ArrayDeque<Long> logins = new ArrayDeque<>();
        private final Map<String, Long> names = new HashMap<>();
        private String pendingName;
        private long pendingSince;
        private long verifiedUntil;
        private long lastSeen;
    }

    private final ShieldSettings settings;
    private final MessageSettings messages;
    private final Clock clock;
    private final AttackDetector attackDetector;
    private final TrustRegistry trustRegistry;
    private final Pattern usernamePattern;
    private final List<Pattern> blockedNames;
    private final Map<IpKey, Attempts> attempts = new ConcurrentHashMap<>();
    private final LongAdder verified = new LongAdder();

    @Inject
    public LoginGuard(
            ShieldSettings settings,
            Clock clock,
            AttackDetector attackDetector,
            TrustRegistry trustRegistry) {
        this.settings = settings;
        this.messages = settings.messages();
        this.clock = clock;
        this.attackDetector = attackDetector;
        this.trustRegistry = trustRegistry;
        try {
            this.usernamePattern = Pattern.compile(settings.usernamePattern());
            this.blockedNames =
                    settings.blockedNames().stream()
                            .map(value -> Pattern.compile(value, Pattern.CASE_INSENSITIVE))
                            .toList();
        } catch (PatternSyntaxException e) {
            throw new IllegalArgumentException("Invalid shield pattern: " + e.getMessage(), e);
        }
    }

    boolean isValidName(String name) {
        return usernamePattern.matcher(name).matches()
                && blockedNames.stream().noneMatch(pattern -> pattern.matcher(name).find());
    }

    Decision invalidName(String name) {
        return Decision.kick(
                usernamePattern.matcher(name).matches()
                        ? messages.blockedName()
                        : messages.invalidName());
    }

    Decision check(IpKey key, String name) {
        long now = clock.millis();
        Attempts state = attempts.computeIfAbsent(key, ignored -> new Attempts());
        synchronized (state) {
            state.lastSeen = now;
            while (!state.logins.isEmpty() && now - state.logins.peekFirst() > 60_000) {
                state.logins.pollFirst();
            }
            if (state.logins.size() >= settings.loginsPerMinutePerIp()) {
                return Decision.kick(messages.tooManyLogins());
            }
            state.logins.addLast(now);
            if (trustRegistry.isTrusted(key)) {
                return Decision.allow();
            }
            if (!remember(state, name, now)) {
                return Decision.kick(messages.tooManyNames());
            }
            attackDetector.recordUnknownLogin();
            if (!attackDetector.isUnderAttack() || state.verifiedUntil > now) {
                return Decision.allow();
            }
            return verify(state, name, now);
        }
    }

    long verifiedCount() {
        return verified.sum();
    }

    void prune() {
        long now = clock.millis();
        attempts.values()
                .removeIf(state -> {
                    synchronized (state) {
                        return now - state.lastSeen > IDLE_MILLIS;
                    }
                });
    }

    private boolean remember(Attempts state, String name, long now) {
        state.names.values().removeIf(seen -> now - seen > NAME_MEMORY_MILLIS);
        String key = name.toLowerCase(Locale.ROOT);
        if (!state.names.containsKey(key) && state.names.size() >= settings.namesPerIp()) {
            return false;
        }
        state.names.put(key, now);
        return true;
    }

    private Decision verify(Attempts state, String name, long now) {
        boolean pending =
                name.equalsIgnoreCase(state.pendingName)
                        && now - state.pendingSince
                                <= settings.verification().windowSeconds() * 1000L;
        if (!pending) {
            state.pendingName = name;
            state.pendingSince = now;
            return Decision.kick(messages.verify());
        }
        if (now - state.pendingSince < settings.verification().minDelayMillis()) {
            return Decision.kick(messages.verifyTooFast());
        }
        if (!attackDetector.tryAdmit()) {
            return Decision.kick(messages.busy());
        }
        state.pendingName = null;
        state.verifiedUntil = now + VERIFIED_MILLIS;
        verified.increment();
        return Decision.allow();
    }
}
