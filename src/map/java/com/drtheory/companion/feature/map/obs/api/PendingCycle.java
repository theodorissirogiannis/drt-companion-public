package com.drtheory.companion.feature.map.obs.api;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The "Next pending" walk of the map: repeated presses visit the pending ("?") chests nearest first, Shift / right
 * click goes back, and it wraps at both ends. Pure (no Minecraft types).
 * <p>
 * The order is fixed by where you stood at the first press (the origin: nearest to it first), so walking while you cycle does not
 * reshuffle it. The position is a cursor (distance from the origin, key) rather than an index, so a chest that gets typed
 * (and leaves the list) between two presses just drops out: the next press continues after where the cursor was. After
 * {@value #RESET_MS} ms without a press the walk starts over from where you are.
 */
public final class PendingCycle {

    public static final long RESET_MS = 20_000L;

    /** One pending chest: {@code key} unique per chest, {@code x z} its centre. */
    public record Target(String key, double x, double z) {}

    /** The result of a press: the target, its place (1-based) in the current list, the list size, and its distance from you. */
    public record Pick(Target target, int rank, int total, double distance) {}

    private double ox, oz, cDist;
    private String cKey;
    private boolean active;
    private long lastAt;

    /** Forgets the cursor: the next press starts at the nearest. */
    public void reset() {
        active = false;
        cKey = null;
    }

    public boolean active() {
        return active;
    }

    /** The next target, or null when nothing is pending. */
    public Pick next(List<Target> targets, double px, double pz, long now) {
        return step(targets, px, pz, now, true);
    }

    /** The previous target (the last one when the walk has just started), or null when nothing is pending. */
    public Pick back(List<Target> targets, double px, double pz, long now) {
        return step(targets, px, pz, now, false);
    }

    private Pick step(List<Target> targets, double px, double pz, long now, boolean forward) {
        if (targets.isEmpty()) {
            reset();
            return null;
        }
        if (!active || now - lastAt > RESET_MS) {
            reset();
            ox = px;
            oz = pz;
        }
        List<Target> order = new ArrayList<>(targets);
        order.sort(Comparator.<Target>comparingDouble(this::fromOrigin).thenComparing(Target::key));
        int at;
        if (cKey == null) {
            at = forward ? 0 : order.size() - 1;
        } else if (forward) {
            at = 0; // wraps when nothing lies after the cursor
            for (int i = 0; i < order.size(); i++)
                if (after(order.get(i))) {
                    at = i;
                    break;
                }
        } else {
            at = order.size() - 1;
            for (int i = order.size() - 1; i >= 0; i--)
                if (before(order.get(i))) {
                    at = i;
                    break;
                }
        }
        Target t = order.get(at);
        active = true;
        lastAt = now;
        cKey = t.key();
        cDist = fromOrigin(t);
        return new Pick(t, at + 1, order.size(), Math.hypot(t.x() - px, t.z() - pz));
    }

    private double fromOrigin(Target t) {
        return Math.hypot(t.x() - ox, t.z() - oz);
    }

    private int compareToCursor(Target t) {
        int c = Double.compare(fromOrigin(t), cDist);
        return c != 0 ? c : t.key().compareTo(cKey);
    }

    private boolean after(Target t) {
        return compareToCursor(t) > 0;
    }

    private boolean before(Target t) {
        return compareToCursor(t) < 0;
    }
}
