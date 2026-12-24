package com.drtheory.companion.core.io;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * The one guard of every contribution (tick entry, HUD row, input handler, chat handler, game hook): {@link #call} runs it,
 * contains a throw, logs it at its boundary, counts it in one window and attributes it to the contribution id.
 * {@link #allowed} is the single local decision point a dispatcher asks before running one (today: not switched off;
 * nothing outside the game ever decides it). Which tick entries, HUD rows and game hooks have stopped after repeated failures: A contribution that fails
 * {@link #LIMIT} times within {@link #WINDOW_MS} is off until {@link #reset} (a disconnect) or a game restart; the
 * player is told once per contribution, through the trip sink, never in chat. A fail-closed contribution (the item
 * lock) is never switched off: {@link #failClosed} only asks for a notice, at most once a minute. The clock is
 * injectable for tests; the sinks are set once by the composition root.
 */
public final class Guard {

    /** What a contribution is, for the crash report and the logs. */
    public enum Kind {
        TICK,
        HUD,
        INPUT,
        CHAT,
        HOOK
    }

    /** What a failing contribution answers: {@code PASS} lets the game go on (and may switch it off); {@code CANCEL} consumes the action and is never switched off. */
    public enum FailMode {
        PASS,
        CANCEL
    }

    /** Failures that switch a contribution off. */
    public static final int LIMIT = 3;

    /** The span in which {@link #LIMIT} failures count. */
    public static final long WINDOW_MS = 60_000;

    private static volatile Consumer<String> tripSink = id -> {};
    private static volatile Consumer<String> closedSink = id -> {};

    private static final Guard SHARED =
            new Guard(System::currentTimeMillis, id -> tripSink.accept(id), id -> closedSink.accept(id));

    private static final String THROW_ID = System.getProperty("drt.selftest.throw");

    private final LongSupplier clock;
    private final Consumer<String> onTrip;
    private final Consumer<String> onClosed;
    private final Map<String, Deque<Long>> failures = new HashMap<>();
    private final Map<String, Kind> off = new HashMap<>();
    private final Map<String, Kind> closedFailing = new HashMap<>();
    private final Set<String> told = new HashSet<>();
    private final Map<String, Long> noticed = new HashMap<>();

    public Guard(LongSupplier clock, Consumer<String> onTrip, Consumer<String> onClosed) {
        this.clock = clock;
        this.onTrip = onTrip;
        this.onClosed = onClosed;
    }

    /** The state the game uses. */
    public static Guard shared() {
        return SHARED;
    }

    /** Sets what tells the player that a contribution {@code id} stopped (a toast; set once at startup). */
    public static void onTrip(Consumer<String> sink) {
        tripSink = sink;
    }

    /** Sets what tells the player that a fail-closed contribution {@code id} keeps failing (a toast). */
    public static void onClosedTrip(Consumer<String> sink) {
        closedSink = sink;
    }

    /** Disconnect: every contribution is on again, and may tell the player once more. */
    public static void resetShared() {
        SHARED.reset();
    }

    /** Dev only: throws for the entry named by {@code -Ddrt.selftest.throw} (bare id or with its prefix); else nothing. */
    public static void selfTest(String id) {
        if (THROW_ID != null && (THROW_ID.equals(id) || id.endsWith(":" + THROW_ID))) {
            throw new IllegalStateException("drt.selftest.throw " + id);
        }
    }

    /** Whether {@code id} has been switched off. */
    public synchronized boolean isOff(String id) {
        return off.containsKey(id);
    }

    /** The one decision point: may the contribution {@code id} run now? False once it was switched off, until {@link #reset}. */
    public synchronized boolean allowed(String id) {
        return !off.containsKey(id);
    }

    /** Counts a failure of {@code id}; the third within the window switches it off and tells the player (once). */
    public synchronized void fail(String id) {
        fail(id, Kind.HOOK);
    }

    private synchronized void fail(String id, Kind kind) {
        if (record(id) >= LIMIT && off.putIfAbsent(id, kind) == null && told.add(id)) onTrip.accept(id);
    }

    /**
     * Counts a failure of a fail-closed {@code id}: it stays on. From the third failure within the window the player is
     * told, then again at most once a minute while it keeps failing.
     */
    public synchronized void failClosed(String id) {
        failClosed(id, Kind.INPUT);
    }

    private synchronized void failClosed(String id, Kind kind) {
        if (record(id) < LIMIT) return;
        closedFailing.put(id, kind);
        long now = clock.getAsLong();
        Long last = noticed.get(id);
        if (last != null && now - last < WINDOW_MS) return;
        noticed.put(id, now);
        onClosed.accept(id);
    }

    private int record(String id) {
        long now = clock.getAsLong();
        Deque<Long> times = failures.computeIfAbsent(id, k -> new ArrayDeque<>());
        times.addLast(now);
        while (!times.isEmpty() && now - times.peekFirst() > WINDOW_MS) times.removeFirst();
        return times.size();
    }

    /** Switches everything on again and forgets the failures. */
    public synchronized void reset() {
        failures.clear();
        off.clear();
        closedFailing.clear();
        told.clear();
        noticed.clear();
    }

    /** What the crash report says: one line per contribution that is off or keeps failing, sorted; empty when all is well. */
    public synchronized List<String> states() {
        Map<String, String> m = new TreeMap<>();
        off.forEach((id, k) -> m.put(id, id + " (" + k + "): off after " + LIMIT + " failures"));
        closedFailing.forEach((id, k) -> m.put(id, id + " (" + k + "): failing, cancels the action"));
        return new ArrayList<>(m.values());
    }

    /**
     * Runs a contribution that observes the game: a throw is logged at {@code id}, counted and attributed to it; while it is
     * off it does not run. Returns false when it did not run to the end.
     */
    public boolean run(String id, Kind kind, FailMode mode, Runnable body) {
        return call(
                id,
                id,
                kind,
                mode,
                () -> {
                    body.run();
                    return Boolean.TRUE;
                },
                () -> Boolean.FALSE);
    }

    /**
     * The one guarded run: {@code body}'s value, or {@code fallback}'s when the contribution is not {@link #allowed}, or throws
     * (the throw is logged at {@code boundary} and counted in the shared window; {@link FailMode#CANCEL} never switches off,
     * and only asks for a notice).
     */
    public <T> T call(String id, String boundary, Kind kind, FailMode mode, Supplier<T> body, Supplier<T> fallback) {
        if (!allowed(id)) return fallback.get();
        try {
            selfTest(id);
            return body.get();
        } catch (VirtualMachineError e) {
            throw e;
        } catch (Throwable e) {
            Failures.boundary(boundary, e);
            if (mode == FailMode.CANCEL) failClosed(id, kind);
            else fail(id, kind);
            return fallback.get();
        }
    }

    /**
     * Runs a hook that observes the game: on a throw it is logged and counted, and while it is off it does not run.
     * {@code id} is {@code hook:<name>}.
     */
    public void run(String id, Runnable body) {
        run(id, Kind.HOOK, FailMode.PASS, body);
    }

    /**
     * Runs a hook that replaces or wraps a vanilla value: on a throw, or while it is off, the answer is
     * {@code vanilla}'s (called lazily).
     */
    public <T> T call(String id, Supplier<T> body, Supplier<T> vanilla) {
        return call(id, id, Kind.HOOK, FailMode.PASS, body, vanilla);
    }
}
