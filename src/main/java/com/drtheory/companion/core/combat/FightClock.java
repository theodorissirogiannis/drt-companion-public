package com.drtheory.companion.core.combat;

/**
 * One kind of fight (PvE or PvP) as the meter and the lines under it share it: a fight starts with a hit dealt or taken and lasts
 * until {@link #GAP} ms after the last hit dealt or taken or heal received in it (the time it takes to heal up after, owner Q1). A heal
 * outside a fight starts nothing. Every per-second number of the fight divides by {@link #seconds()}. Pure.
 */
public final class FightClock {

    /** A fight ends this long after its last hit or heal. */
    public static final long GAP = 10_000;

    private long start, last;

    /** A hit dealt or taken at {@code now}; true when it starts a new fight. */
    public boolean hit(long now) {
        boolean fresh = !fighting(now);
        if (fresh) start = now;
        last = Math.max(last, now);
        return fresh;
    }

    /** A heal received at {@code now}: it keeps a running fight going, and starts none. */
    public void heal(long now) {
        if (fighting(now)) last = Math.max(last, now);
    }

    /** Whether a fight runs at {@code now}. */
    public boolean fighting(long now) {
        return last > 0 && now - last <= GAP;
    }

    /** When the current (or last) fight started; 0 before the first. */
    public long start() {
        return start;
    }

    /** The current (or last) fight's last hit or heal; 0 before the first. */
    public long last() {
        return last;
    }

    /** The fight's length: from its first event to its last, plus one second (so a one-hit fight is not infinite). */
    public double seconds() {
        return last == 0 ? 1.0 : (last - start) / 1000.0 + 1.0;
    }

    /** Forgets every fight (disconnect). */
    public void reset() {
        start = last = 0;
    }
}
