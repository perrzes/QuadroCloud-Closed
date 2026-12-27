package de.perrzes.quadrocloud.shield.engine;

final class RateWindow {
    private static final int SLOTS = 10;

    private final long[] seconds = new long[SLOTS];
    private final int[] counts = new int[SLOTS];

    synchronized void add(long nowMillis) {
        long second = nowMillis / 1000;
        int slot = (int) (second % SLOTS);
        if (seconds[slot] != second) {
            seconds[slot] = second;
            counts[slot] = 0;
        }
        counts[slot]++;
    }

    synchronized int sum(long nowMillis, int windowSeconds) {
        long second = nowMillis / 1000;
        int total = 0;
        for (int i = 0; i < SLOTS; i++) {
            long age = second - seconds[i];
            if (age >= 0 && age < windowSeconds) {
                total += counts[i];
            }
        }
        return total;
    }
}
