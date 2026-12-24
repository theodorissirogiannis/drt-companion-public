package com.drtheory.companion.feature.capture;

import com.drtheory.companion.core.domain.EventMobs;
import java.util.ArrayDeque;

/**
 * Tells the kills of a rift or an infernal gateway from the kills of the world (not pure: it remembers where the event mobs died). Those
 * mobs (Rift Minions, Infernal Imps and Witches) drop nothing of their own: an event pays through its reward, so counting their kills
 * made a tier look dry for thousands of kills. The Infernal Daemons and Skeletons a gateway also spawns are regional mobs elsewhere: they
 * are the event's only when an event mob died within {@link EventMobs#PACK_RADIUS} blocks in the last {@link #WINDOW_MS} (the map's rule).
 * Live play and the history read each use their own instance, fed in time order.
 */
final class DryEvents {

    /** How long an event mob's death makes the pack mobs near it count as the event's. */
    static final long WINDOW_MS = 600_000L;

    private record At(long t, double x, double z) {}

    private final ArrayDeque<At> recent = new ArrayDeque<>();

    /** Whether the kill of {@code name} at ({@code x}, {@code z}) at time {@code t} belongs to an event; event mobs are remembered. */
    boolean event(String name, double x, double z, long t) {
        if (name == null) return false;
        while (!recent.isEmpty() && t - recent.peekFirst().t > WINDOW_MS) recent.pollFirst();
        if (EventMobs.EVENT_MOBS.contains(name)) {
            recent.addLast(new At(t, x, z));
            return true;
        }
        if (!EventMobs.EVENT_PACK.contains(name)) return false;
        for (At a : recent) if (Math.hypot(a.x - x, a.z - z) <= EventMobs.PACK_RADIUS) return true;
        return false;
    }
}
