package com.drtheory.companion.feature.capture;

/**
 * The decisions behind "a dungeon starts and ends a run" (pure, no Minecraft types): which run the dungeon started, whether an entry starts
 * one, and when it ends. {@link RunTracker} does the starting, ending and naming; this holds the state and says what to do.
 */
public final class DungeonRunState {

    /** How long the dungeon dimension may stay unseen after "You have entered" before the entry counts as failed. */
    public static final long DIMENSION_TIMEOUT_MS = 60_000L;
    /** Start reason prefix of the runs this starts (stored in the run, so a resumed run is recognised). */
    public static final String REASON_PREFIX = "dungeon: ";

    /** Start reason prefix of the runs the mod starts by itself when you leave a safe zone. */
    public static final String REASON_AUTO_PREFIX = "left_safe_zone";

    public enum Entry {
        START,
        SAME,
        IGNORE
    }

    /** Whether a run was started by the mod, not by the player: an automatic zone run, a dungeon's or a conquest's run. A null / unknown reason counts as the player's. */
    public static boolean automatic(String startReason) {
        return startReason != null
                && (startReason.startsWith(REASON_AUTO_PREFIX)
                        || startReason.startsWith(REASON_PREFIX)
                        || startReason.startsWith(ConquestRunState.REASON_PREFIX));
    }

    private String runId, dungeon;
    private boolean dimSeen;
    private long enteredAt;

    /**
     * An entry line.
     *
     * @param enabled      the "Start a run in dungeons" setting
     * @param activeRunId  the id of the run active now, null for none
     * @param activeReason the start reason of the active run (see {@link #automatic})
     * @return START (start a run, then call {@link #started}; an active automatic run is ended by that), SAME (the dungeon's own run is still
     *         active: a reconnect, keep it) or IGNORE (disabled, or a run the player started is active and is kept)
     */
    public Entry entered(String name, boolean enabled, String activeRunId, String activeReason) {
        if (name == null || name.isBlank()) return Entry.IGNORE;
        if (runId != null && runId.equals(activeRunId) && name.trim().equalsIgnoreCase(dungeon)) return Entry.SAME;
        if (!enabled) return Entry.IGNORE;
        if (activeRunId != null && !automatic(activeReason))
            return Entry.IGNORE; // the player's own run is kept as it is
        return Entry.START; // none, or an automatic run (zone banner racing the entry): the dungeon's run replaces it
    }

    public void started(String id, String name, long now) {
        runId = id;
        dungeon = name == null ? null : name.trim();
        dimSeen = false;
        enteredAt = now;
    }

    /** A resumed run (after a restart): linked again when it was started by a dungeon, so it still ends with it. */
    public void resume(String id, String startReason, long now) {
        if (id == null || startReason == null || !startReason.startsWith(REASON_PREFIX)) return;
        started(id, startReason.substring(REASON_PREFIX.length()), now);
    }

    /** Every tick while linked: whether the run should end now (the dimension was seen and left, or never seen within the timeout). */
    public boolean dimension(boolean inDungeonDimension, long now) {
        if (runId == null) return false;
        if (inDungeonDimension) {
            dimSeen = true;
            return false;
        }
        return dimSeen || now - enteredAt > DIMENSION_TIMEOUT_MS;
    }

    /** The dungeon ended: whether the run active now is the one it started (and so is to be ended); the link is cleared either way. */
    public boolean ended(String activeRunId) {
        boolean mine = runId != null && runId.equals(activeRunId);
        runId = null;
        dungeon = null;
        return mine;
    }

    public boolean linked() {
        return runId != null;
    }

    public String runId() {
        return runId;
    }
}
