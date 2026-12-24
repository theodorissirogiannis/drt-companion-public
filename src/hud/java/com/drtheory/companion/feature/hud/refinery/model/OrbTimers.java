package com.drtheory.companion.feature.hud.refinery.model;

import com.drtheory.companion.core.config.StateFile;
import com.drtheory.companion.feature.hud.refinery.model.RefineryText.Kind;
import com.drtheory.companion.feature.hud.refinery.model.RefineryText.OrbItem;
import org.jspecify.annotations.Nullable;

/**
 * The refinery's orb slots, one per kind (whoever refines), kept in {@code state/refinery.json} so they survive a relog. Keys per kind
 * ({@code divinity.}, {@code reforge.}): {@code who} (the refiner's name; absent in files of before 3.1.3 batch R, where it is the player's own), {@code phase} ("running" or "ready", absent when nothing is refining), {@code end} (ms, absent
 * when only the start is known), {@code exact} (1 when the end came from the screen's remaining time), {@code full} (ms, the last
 * "Refinement Time" the idle item showed: what a refinement of this kind takes now).
 */
public final class OrbTimers {

    public static final String RUNNING = "running";
    public static final String READY = "ready";

    /** What the HUD shows for one kind. */
    public record View(
            Kind kind,
            boolean ready,
            boolean known,
            long leftMs,
            @Nullable String refiner) {
        /** One of the player's own. */
        public View(Kind kind, boolean ready, boolean known, long leftMs) {
            this(kind, ready, known, leftMs, null);
        }
    }

    private final StateFile state;

    public OrbTimers(StateFile state) {
        this.state = state;
    }

    private static String key(Kind k, String field) {
        return k.id() + "." + field;
    }

    private long getLong(Kind k, String field, long def) {
        try {
            return Long.parseLong(state.getString(key(k, field), ""));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private void clear(Kind k) {
        for (String f : new String[] {"phase", "end", "exact", "who"}) state.setString(key(k, f), "");
    }

    /** The last full duration seen for the kind (ms; 0 is "Instant"), or -1 when never seen. */
    public long full(Kind k) {
        return getLong(k, "full", -1);
    }

    /** The phase of the kind: {@link #RUNNING}, {@link #READY} or "". */
    public String phase(Kind k) {
        return state.getString(key(k, "phase"), "");
    }

    /** The refiner's name of the kind, "" when none was stored (the old own-only shape: the player's own). */
    private String who(Kind k) {
        return state.getString(key(k, "who"), "");
    }

    /** Whether the kept refinement is someone else's than {@code refiner} (the old shape, without a name, is taken as the same). */
    private boolean otherRefiner(Kind k, String refiner) {
        String kept = who(k);
        return !kept.isEmpty() && !kept.equalsIgnoreCase(refiner);
    }

    private static boolean isMine(String who, String me) {
        return who.isEmpty() || who.equalsIgnoreCase(me);
    }

    /** An orb item of the screen, seen by the player named {@code me}: whoever refines is tracked. */
    public void onScreen(OrbItem item, String me, long now) {
        Kind k = item.kind();
        String refiner = item.refiner() == null ? "" : item.refiner();
        switch (item.phase()) {
            case IDLE -> {
                if (item.ms() >= 0) state.setString(key(k, "full"), Long.toString(item.ms()));
                clear(k); // nothing is refining: it was claimed or cancelled
            }
            case RUNNING -> {
                if (otherRefiner(k, refiner)) clear(k);
                state.setString(key(k, "phase"), RUNNING);
                state.setString(key(k, "who"), refiner);
                if (item.ms() >= 0) {
                    state.setString(key(k, "end"), Long.toString(now + item.ms()));
                    state.setString(key(k, "exact"), "1");
                }
            }
            case DONE -> {
                if (otherRefiner(k, refiner)) clear(k);
                state.setString(key(k, "phase"), READY);
                state.setString(key(k, "who"), refiner);
                state.setString(key(k, "exact"), "1");
                if (getLong(k, "end", -1) < 0) state.setString(key(k, "end"), Long.toString(now));
            }
        }
    }

    /** A "started a divine / reforge refinement" line of {@code who} (anyone): the end is the remembered duration, when there is one. */
    public void onStarted(Kind k, String who, long now) {
        long full = full(k);
        clear(k);
        state.setString(key(k, "phase"), RUNNING);
        state.setString(key(k, "who"), who);
        if (full > 0) state.setString(key(k, "end"), Long.toString(now + full));
        // "Instant" (0) or never seen: the screen will say; no end is guessed.
    }

    /** The orb was claimed (by anyone): the kind is free. */
    public void onClaimed(Kind k) {
        clear(k);
    }

    /**
     * Moves a finished timer to ready. Returns the player's own kinds ({@code me}) that became ready by time just now (to say so once).
     */
    public java.util.List<Kind> tick(long now, String me) {
        java.util.List<Kind> done = new java.util.ArrayList<>();
        for (Kind k : Kind.values()) {
            if (!RUNNING.equals(phase(k))) continue;
            long end = getLong(k, "end", -1);
            if (end >= 0 && now >= end) {
                state.setString(key(k, "phase"), READY);
                if (isMine(who(k), me)) done.add(k);
            }
        }
        return done;
    }

    /** The timers to show, whoever refines: running ones (with the time left, when known) and ready ones. */
    public java.util.List<View> views(long now, String me) {
        java.util.List<View> out = new java.util.ArrayList<>();
        for (Kind k : Kind.values()) {
            String phase = phase(k);
            String who = who(k);
            String other = isMine(who, me) ? null : who;
            if (READY.equals(phase)) out.add(new View(k, true, true, 0, other));
            else if (RUNNING.equals(phase)) {
                long end = getLong(k, "end", -1);
                out.add(new View(k, false, end >= 0, Math.max(0, end - now), other));
            }
        }
        return out;
    }
}
