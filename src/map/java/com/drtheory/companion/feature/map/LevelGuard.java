package com.drtheory.companion.feature.map;

/**
 * Decides when the map world may be trusted again after the client level changed. A new {@code ClientLevel} object means
 * a join, a shard switch (lobby -> "Loading Shard" -> spawn), a respawn into a new level or a disconnect: whatever area
 * the region tab showed before says nothing about where the player is now (a recorded shard switch filed ~25 Cyrennica
 * chunks under Avalon City while the old world was kept). So a level change forgets the world, and the world only
 * resolves again from a region tab that was drawn <em>after</em> the change. Pure: the level is only compared by
 * identity, the clock is passed in.
 */
public final class LevelGuard {

    private Object level;
    private long changedAtMs;

    /**
     * Call every tick with the current level (null = none).
     *
     * @return true when the level is a different object than at the last call (the caller resets its world)
     */
    public boolean observe(Object currentLevel, long nowMs) {
        if (currentLevel == level) return false;
        level = currentLevel;
        changedAtMs = nowMs;
        return true;
    }

    /**
     * The region-tab area the world may be resolved from: {@code area} when the tab was drawn after the last level
     * change, else null (stale, drawn for the previous level).
     */
    public String trustedArea(String area, long tabRenderedAtMs) {
        return tabRenderedAtMs > changedAtMs ? area : null;
    }

    /** Milliseconds since the level last changed (0 before the first level). */
    public long sinceChange(long nowMs) {
        return Math.max(0, nowMs - changedAtMs);
    }
}
