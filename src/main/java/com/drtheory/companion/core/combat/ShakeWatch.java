package com.drtheory.companion.core.combat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds what the Warrior's Shake It Off cleared. DR prints nothing for it; an ailment on the player is a vanilla effect that
 * disappears with more than {@link #EARLY_MS} left (the owner's test of 2026-12-26: four ended after 0.8 to 2.1 s of 8 s). Fed the
 * time left of each ailment now, once per tick; the poison ailment is not watched, a life-steal heal ends it early too.
 */
public final class ShakeWatch {

    /** An ailment that ends with more than this left was cleared, not run out. */
    public static final long EARLY_MS = 1500L;

    /** An ailment cleared early: its key and the milliseconds it had left. */
    public record Cleared(String ailment, long leftMs) {}

    private final Map<String, Long> last = new LinkedHashMap<>();

    /**
     * The ailments that disappeared since the last call with more than {@link #EARLY_MS} left.
     *
     * @param leftMs ailment key to the time left now of each ailment on the player
     * @param count whether the node is chosen; when false nothing is counted
     */
    public List<Cleared> step(Map<String, Long> leftMs, boolean count) {
        List<Cleared> out = new ArrayList<>();
        for (Map.Entry<String, Long> e : last.entrySet())
            if (count && !leftMs.containsKey(e.getKey()) && e.getValue() > EARLY_MS)
                out.add(new Cleared(e.getKey(), e.getValue()));
        last.clear();
        last.putAll(leftMs);
        return out;
    }

    /** Forgets what was seen (another world, death, a new player): nothing that vanished with it was cleared. */
    public void reset() {
        last.clear();
    }
}
