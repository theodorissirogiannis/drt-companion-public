package com.drtheory.companion.feature.capture.conquest.api;

import com.drtheory.companion.feature.capture.run.api.RunReasons;

/**
 * The decisions behind "a conquest starts and ends a run" (pure, no Minecraft types): whether an entry starts a run, which run the conquest owns
 * and when it ends by the player leaving. {@code RunTracker} starts, ends and names the run; {@code ConquestRuns} feeds this every tick.
 *
 * <p>Dying in a conquest sends you out of its dimension until DR lets you join again (about a minute and a half), so leaving the dimension ends
 * the run only after {@link #LEAVE_GRACE_MS}; the run otherwise ends with the conquest ("has ended", see {@code Conquest.finished()}).
 */
public final class ConquestRunState {

    /** Start reason prefix of the runs a conquest starts (stored in the run, so a resumed run is recognised). */
    public static final String REASON_PREFIX = RunReasons.CONQUEST_PREFIX;

    /** How long the conquest's dimension may stay left before the run ends: longer than DR's wait after a death in it. */
    public static final long LEAVE_GRACE_MS = 3 * 60_000L;

    /** How long to wait for the conquest's name (tab header, chat) before the run is named "Conquest #n". */
    public static final long NAME_WAIT_MS = 20_000L;

    /** The name a conquest run gets when none was read. */
    public static final String UNKNOWN_NAME = "Conquest";

    public enum Entry {
        START,
        SAME,
        IGNORE
    }

    public enum Action {
        NONE,
        START,
        END
    }

    private String runId, name;
    private long linkedSeq;
    private long firstSeenAt, leftAt;
    private boolean declined;

    /**
     * A conquest world was entered.
     *
     * @param enabled      the "Start a run in conquests" setting
     * @param activeRunId  the id of the run active now, null for none
     * @param activeReason its start reason (see {@link RunReasons#automatic})
     * @return START (start a run, then call {@link #started}), SAME (the conquest's own run is active: keep it) or IGNORE (disabled, or a run the
     *         player started is active and is kept)
     */
    public Entry entered(boolean enabled, String activeRunId, String activeReason) {
        if (runId != null && runId.equals(activeRunId)) return Entry.SAME;
        if (!enabled) return Entry.IGNORE;
        if (activeRunId != null && !RunReasons.automatic(activeReason)) return Entry.IGNORE;
        return Entry.START;
    }

    /** The run for the conquest {@code conquestName} started; {@code seenEndings} is the number of conquest endings already known. */
    public void started(String id, String conquestName, long seenEndings, long now) {
        runId = id;
        name = conquestName;
        linkedSeq = seenEndings;
        leftAt = now;
        declined = false;
    }

    /** A resumed run (after a restart) is linked again when a conquest started it; the ending counter starts from {@code seenEndings}. */
    public void resume(String id, String startReason, long seenEndings, long now) {
        if (id == null || startReason == null || !startReason.startsWith(REASON_PREFIX)) return;
        started(id, startReason.substring(REASON_PREFIX.length()), seenEndings, now);
    }

    /** Every tick: what to do now. {@code nameKnown} says whether the conquest's name was read, {@code inConquestDimension} where the player is. */
    public Action poll(boolean inConquestDimension, boolean nameKnown, long now) {
        if (runId == null) {
            if (!inConquestDimension) {
                firstSeenAt = 0;
                declined = false;
                return Action.NONE;
            }
            if (declined) return Action.NONE;
            if (firstSeenAt == 0) firstSeenAt = now;
            return nameKnown || now - firstSeenAt >= NAME_WAIT_MS ? Action.START : Action.NONE;
        }
        if (inConquestDimension) {
            leftAt = 0;
            return Action.NONE;
        }
        if (leftAt == 0) leftAt = now;
        return now - leftAt >= LEAVE_GRACE_MS ? Action.END : Action.NONE;
    }

    /** The entry did not start a run (disabled, or the player's own run is active): do not ask again until the dimension is left. */
    public void declined() {
        declined = true;
    }

    /** The conquest is over: whether the run active now is the one it started (and so is to be ended); the link is cleared either way. */
    public boolean ended(String activeRunId) {
        boolean mine = runId != null && runId.equals(activeRunId);
        runId = null;
        name = null;
        firstSeenAt = 0;
        return mine;
    }

    public boolean linked() {
        return runId != null;
    }

    public String runId() {
        return runId;
    }

    /** The conquest's name the run was started with, or null when none is linked. */
    public String name() {
        return name;
    }

    /** The number of endings the conquest tracker had counted when the run started: only a later one is this conquest's. */
    public long linkedSeq() {
        return linkedSeq;
    }

    /** Whether an ending of the conquest called {@code ended} is the one of the linked run's conquest. */
    public boolean isMine(String ended) {
        return runId != null
                && ended != null
                && (UNKNOWN_NAME.equals(name) || ended.trim().equalsIgnoreCase(name));
    }
}
