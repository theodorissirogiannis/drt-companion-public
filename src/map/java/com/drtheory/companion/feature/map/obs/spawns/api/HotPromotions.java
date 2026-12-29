package com.drtheory.companion.feature.map.obs.spawns.api;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Tells a mob that a Hot Zone promoted to an elite from a real elite. DR shows a purple {@code witch} particle burst (count 100,
 * no tint) at the mob's spawn point; the bold-named mob appears 0.2 to 0.9 s later at exactly that spot (a recorded capture of
 * 2026-12-02 and 93 earlier debug sessions: 92 of 92 bold mobs near such a burst were in the running hot zone's region; none of the
 * 493 bold mobs outside it had one, 87 of those spawned in view; {@code witch} bursts of 35 / 50 are something else).
 * <p>
 * A burst is kept for a few seconds and a mob's first sight for as long; whichever comes second finds the other: a burst within
 * {@value #NEAR_H} blocks horizontally and {@value #NEAR_V} vertically of the mob's first position and within {@value #WINDOW_MS} ms
 * of its first sight (either side) marks the mob (by UUID) as promoted, and it stays so. {@link #pending} tells that an elite
 * was seen so recently that its burst may still come ({@value #HOLD_MS} ms), so the spawn recorder waits instead of filing an Elite
 * area. Pure and single-threaded (the client thread feeds both the particle hook and the entity scan).
 */
public final class HotPromotions {

    public static final int MIN_COUNT = 100;
    public static final double NEAR_H = 1.0, NEAR_V = 1.5;
    public static final long WINDOW_MS = 2000L, HOLD_MS = 600L;
    private static final int MAX_KEPT = 4096;

    /** The shared instance the particle hook and the entity scan use. */
    public static final HotPromotions SHARED = new HotPromotions();

    private record Burst(double x, double y, double z, long t) {}

    private record Sight(double x, double y, double z, long t) {}

    private final ArrayDeque<Burst> bursts = new ArrayDeque<>();
    private final Map<String, Sight> sights = new HashMap<>();
    private final Set<String> promoted = new HashSet<>();
    private final Set<String> decided = new HashSet<>();

    /** A particle packet: only {@code witch} with a count of {@value #MIN_COUNT} or more is a promotion burst. */
    public void onParticle(String type, double x, double y, double z, int count, long now) {
        if (!"witch".equals(type) || count < MIN_COUNT) return;
        prune(now);
        bursts.add(new Burst(x, y, z, now));
        for (Map.Entry<String, Sight> e : sights.entrySet()) {
            if (!promoted.contains(e.getKey()) && matches(e.getValue(), bursts.peekLast())) promoted.add(e.getKey());
        }
    }

    /** An elite mob seen by the scan (called every scan; only the first sight of a UUID counts). Returns whether it is promoted. */
    public boolean seen(String uuid, double x, double y, double z, long now) {
        if (promoted.contains(uuid)) return true;
        if (decided.contains(uuid)) return false;
        Sight s = sights.get(uuid);
        if (s == null) {
            prune(now);
            s = new Sight(x, y, z, now);
            sights.put(uuid, s);
            for (Burst b : bursts)
                if (matches(s, b)) {
                    promoted.add(uuid);
                    return true;
                }
            return false;
        }
        if (now - s.t() > WINDOW_MS) { // no burst came: a real elite for good
            sights.remove(uuid);
            decided.add(uuid);
        }
        return false;
    }

    public boolean isPromoted(String uuid) {
        return promoted.contains(uuid);
    }

    /** Whether the mob was first seen under {@value #HOLD_MS} ms ago and no burst has matched it yet: its kind is not known. */
    public boolean pending(String uuid, long now) {
        Sight s = sights.get(uuid);
        return s != null && !promoted.contains(uuid) && now - s.t() < HOLD_MS;
    }

    public void reset() {
        bursts.clear();
        sights.clear();
        promoted.clear();
        decided.clear();
    }

    private static boolean matches(Sight s, Burst b) {
        return Math.abs(s.t() - b.t()) <= WINDOW_MS
                && Math.hypot(s.x() - b.x(), s.z() - b.z()) <= NEAR_H
                && Math.abs(s.y() - b.y()) <= NEAR_V;
    }

    private void prune(long now) {
        for (Iterator<Burst> it = bursts.iterator(); it.hasNext(); ) {
            if (now - it.next().t() > 2 * WINDOW_MS) it.remove();
            else break; // oldest first
        }
        for (Iterator<Map.Entry<String, Sight>> it = sights.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Sight> e = it.next();
            if (now - e.getValue().t() > 2 * WINDOW_MS) { // its window is over: it stays what it was
                if (!promoted.contains(e.getKey())) decided.add(e.getKey());
                it.remove();
            }
        }
        if (promoted.size() > MAX_KEPT) promoted.clear();
        if (decided.size() > MAX_KEPT) decided.clear();
    }
}
