package com.drtheory.companion.feature.qol.death;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Counts each killer's kills: {@value #KILLS} kills inside {@code WINDOW_MS} (5 minutes) is a rampage. It fires once, then forgets that
 * killer's kills, so the next alert needs {@value #KILLS} new ones. Pure; the number of killers kept is bounded.
 */
final class RampageCounter {

    static final int KILLS = 5;
    static final long WINDOW_MS = 5 * 60_000L;
    static final int MAX_KILLERS = 256;

    private final Map<String, Deque<Long>> kills = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Deque<Long>> eldest) {
            return size() > MAX_KILLERS;
        }
    };

    /** Records a kill by {@code killer} at {@code timeMs}; true when it completes a rampage. */
    boolean kill(String killer, long timeMs) {
        Deque<Long> times = kills.computeIfAbsent(killer, k -> new ArrayDeque<>());
        while (!times.isEmpty() && timeMs - times.peekFirst() >= WINDOW_MS) times.pollFirst();
        times.addLast(timeMs);
        if (times.size() < KILLS) return false;
        kills.remove(killer);
        return true;
    }

    void reset() {
        kills.clear();
    }

    int tracked() {
        return kills.size();
    }
}
