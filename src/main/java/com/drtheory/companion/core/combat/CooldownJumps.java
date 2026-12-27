package com.drtheory.companion.core.combat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Finds the Reaver's Death Rites ("killing an enemy has a chance to reduce the cooldown of Death's Grasp by 2 seconds").
 * DR prints nothing for it; the cooldown is the overlay of the class ability's status-row slot, which shrinks in steps of
 * 1/16 and so tells when the cooldown will end: a step to {@code k} sixteenths at time t means the end is at
 * {@code t + k * length / 16}. Without a proc every step gives the same end (the owner's recording of 2026-12-26: within
 * 0.2 s); a proc moves it 2 s earlier, so a step whose end is at least {@link #MIN_EARLY_MS} earlier than the last step's,
 * with a kill from {@link #BEFORE_MS} before it to {@link #AFTER_MS} after it, is a proc (one per 2 s of shift, never more
 * than the kills in the window). An estimate: the steps are 2.9 s apart and a kill's time is the death noticed in the world.
 * Fed from the HUD (the overlay's steps) and the kill tracker (kills); {@link #poll} gives the procs found since the last call.
 */
public final class CooldownJumps {

    /** A step must bring the end this much earlier than the last step did to count (a proc is 2 s). */
    public static final long MIN_EARLY_MS = 700L;

    /** What one proc takes off the cooldown. */
    public static final long PROC_MS = 2000L;

    /** A kill counts for a step from this long before it ... */
    public static final long BEFORE_MS = 1500L;

    /** ... to this long after it (the death is noticed a moment after the overlay moved). */
    public static final long AFTER_MS = 700L;

    private record Early(long at, long ms) {}

    private final ArrayDeque<Long> kills = new ArrayDeque<>();
    private final List<Early> pending = new ArrayList<>();
    private long endAt;
    private boolean has;

    /** An enemy of yours died at {@code t}. */
    public synchronized void kill(long t) {
        kills.addLast(t);
    }

    /**
     * The overlay of the cooling class ability changed to {@code k} sixteenths at {@code t} (16 = a cycle started, 0 = ready).
     *
     * @param lengthMs the cooldown's length, 0 when not known yet (nothing is found in a cycle without it)
     */
    public synchronized void step(long t, int k, long lengthMs) {
        if (k >= 16 || lengthMs <= 0) {
            has = false;
            return;
        }
        long end = t + k * lengthMs / 16;
        if (has && endAt - end >= MIN_EARLY_MS) pending.add(new Early(t, endAt - end));
        endAt = end;
        has = k > 0;
    }

    /** The procs of the steps that are old enough to know their kills, found since the last call. */
    public synchronized int poll(long now) {
        int procs = 0;
        for (var it = pending.iterator(); it.hasNext(); ) {
            Early e = it.next();
            if (e.at + AFTER_MS > now) continue;
            it.remove();
            int inWindow = 0;
            for (long k : kills) if (k >= e.at - BEFORE_MS && k <= e.at + AFTER_MS) inWindow++;
            procs += Math.min(inWindow, (int) Math.max(1, Math.round(e.ms / (double) PROC_MS)));
        }
        while (!kills.isEmpty() && kills.peekFirst() < now - 10_000L) kills.removeFirst();
        return procs;
    }

    /** Forgets everything (another world). */
    public synchronized void reset() {
        kills.clear();
        pending.clear();
        has = false;
    }
}
