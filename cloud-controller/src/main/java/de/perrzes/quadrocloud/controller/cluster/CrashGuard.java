package de.perrzes.quadrocloud.controller.cluster;

import com.google.inject.Inject;
import com.google.inject.Singleton;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

@Singleton
final class CrashGuard {
    private static final int MAX_CRASHES = 3;
    private static final long WINDOW_MILLIS = Duration.ofMinutes(10).toMillis();
    private static final long PAUSE_MILLIS = Duration.ofMinutes(5).toMillis();

    private final Map<String, Deque<Long>> crashes = new HashMap<>();
    private final Map<String, Long> pausedUntil = new HashMap<>();

    @Inject
    CrashGuard() {}

    boolean recordCrash(String group, long now) {
        Deque<Long> recent = crashes.computeIfAbsent(group, ignored -> new ArrayDeque<>());
        recent.addLast(now);
        while (now - recent.getFirst() > WINDOW_MILLIS) {
            recent.removeFirst();
        }
        if (recent.size() < MAX_CRASHES) {
            return false;
        }
        recent.clear();
        pausedUntil.put(group, now + PAUSE_MILLIS);
        return true;
    }

    boolean isPaused(String group, long now) {
        return pausedUntil.getOrDefault(group, 0L) > now;
    }

    void reset(String group) {
        crashes.remove(group);
        pausedUntil.remove(group);
    }
}
