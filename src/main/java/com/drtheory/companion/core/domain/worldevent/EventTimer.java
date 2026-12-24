package com.drtheory.companion.core.domain.worldevent;

/**
 * The one timer behind a timed event (the hot zone, a conquest): where it is, the absolute time it ends and when it was last
 * read. Built so a stale event can never stay on screen (a player may log out or miss the end message):
 * <ul>
 * <li>every reading of the remaining time sets the end to {@code now + remaining}; a minute-rounded reading only moves an end that
 * already differs by more than a minute, so a coarse tab header does not jerk a precise objectives reading around;</li>
 * <li>the event is dropped once its end has passed;</li>
 * <li>an announced start ("beginning in 15 minutes") is kept until its start time plus a short grace, then dropped unless a
 * reading of the running event arrived;</li>
 * <li>after a server / world change the event survives only if a fresh reading comes within {@link #GRACE_MS}.</li>
 * </ul>
 * Every method takes the time as a parameter (tests inject a clock). Thread-safe.
 */
public final class EventTimer {

    /** How long after a world change the event waits for a fresh reading before it is cleared. */
    public static final long GRACE_MS = 15_000L;
    /** How long past its announced start an event that was never read as running is kept. */
    public static final long UPCOMING_GRACE_MS = 120_000L;
    /** A coarse (minute-rounded) reading changes an end only when it differs by more than this. */
    public static final long COARSE_MS = 60_000L;

    private String place;
    private long endsAt, startsAt, lastReading, changedAt;
    private boolean estimated;

    /**
     * A reading of the remaining time: the event is running at {@code place} and ends in {@code seconds}. {@code exact} = to the
     * second (the objectives panel), else minute-rounded (tab header, chat). Returns whether the event is new or moved to another place.
     */
    public synchronized boolean reading(String place, long seconds, boolean exact, long now) {
        boolean changed = this.place == null || !this.place.equalsIgnoreCase(place);
        long end = now + Math.max(0, seconds) * 1000L;
        if (changed || exact || estimated || endsAt == 0 || Math.abs(end - endsAt) > COARSE_MS) endsAt = end;
        this.place = place;
        this.startsAt = 0;
        this.estimated = false;
        lastReading = now;
        return changed;
    }

    /** An announced start ("beginning in 15 minutes"): the event is not running yet and starts at now + seconds. */
    public synchronized boolean startsIn(String place, long seconds, long now) {
        boolean changed = this.place == null || !this.place.equalsIgnoreCase(place);
        if (changed || endsAt == 0) {
            this.place = place;
            endsAt = 0;
            estimated = false;
        }
        if (endsAt == 0) startsAt = now + Math.max(0, seconds) * 1000L;
        lastReading = now;
        return changed;
    }

    /** The event is running but nothing says for how long (a "has begun" line, a leaderboard): assume {@code assumeSeconds}; any reading replaces it. */
    public synchronized boolean runningUntilTold(String place, long assumeSeconds, long now) {
        boolean changed = this.place == null || !this.place.equalsIgnoreCase(place);
        if (changed || endsAt == 0 || estimated) {
            endsAt = now + Math.max(0, assumeSeconds) * 1000L;
            estimated = true;
        }
        this.place = place;
        startsAt = 0;
        lastReading = now;
        return changed;
    }

    /** Forgets the event. Returns whether there was one. */
    public synchronized boolean clear() {
        boolean was = place != null;
        place = null;
        endsAt = startsAt = lastReading = changedAt = 0;
        estimated = false;
        return was;
    }

    /** The server or world changed: the event stays only if a reading arrives within {@link #GRACE_MS}. */
    public synchronized void worldChanged(long now) {
        if (place != null) changedAt = now;
    }

    /** Whether an event is on (running or announced) at {@code now}; expired ones are dropped here. */
    public synchronized boolean active(long now) {
        if (place == null) return false;
        if (changedAt > 0) {
            if (lastReading >= changedAt) changedAt = 0;
            else if (now - changedAt > GRACE_MS) {
                clear();
                return false;
            }
        }
        if (endsAt > 0 && now >= endsAt) {
            clear();
            return false;
        }
        if (endsAt == 0 && startsAt > 0 && now >= startsAt + UPCOMING_GRACE_MS) {
            clear();
            return false;
        }
        return true;
    }

    /** The place of the event, or null when none is on. */
    public synchronized String place(long now) {
        return active(now) ? place : null;
    }

    /** Whether the event is announced but has not started yet. */
    public synchronized boolean upcoming(long now) {
        return active(now) && endsAt == 0 && startsAt > 0;
    }

    /** Whether the end is only an assumption (no reading gave it). */
    public synchronized boolean estimated(long now) {
        return active(now) && estimated;
    }

    /** The absolute end time in ms, or 0 when none is on or it is not known (announced events). */
    public synchronized long endsAt(long now) {
        return active(now) ? endsAt : 0;
    }

    /** The announced start time in ms, or 0. */
    public synchronized long startsAt(long now) {
        return active(now) ? startsAt : 0;
    }

    /** Seconds until the end (rounded up), or 0. */
    public synchronized long secondsLeft(long now) {
        return active(now) && endsAt > 0 ? Math.max(0, (endsAt - now + 999L) / 1000L) : 0;
    }
}
