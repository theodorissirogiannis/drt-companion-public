package com.drtheory.companion.feature.map;

/**
 * Whether the player counts as underground, with a delay so the map doesn't flicker between layers at a cave mouth or
 * a doorway: a change of the raw reading only counts once it held for {@link #HOLD_TICKS} client ticks. Pure.
 */
public final class UndergroundTracker {

    public static final int HOLD_TICKS = 20;

    private boolean state;
    private int streak;

    /** Feed the raw reading once per tick; returns the settled state. */
    public boolean update(boolean raw) {
        if (raw == state) {
            streak = 0;
        } else if (++streak >= HOLD_TICKS) {
            state = raw;
            streak = 0;
        }
        return state;
    }

    public boolean underground() {
        return state;
    }

    /** Forget everything (new level). */
    public void reset() {
        state = false;
        streak = 0;
    }
}
