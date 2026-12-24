package com.drtheory.companion.platform.session;

import com.drtheory.companion.core.id.Id;
import com.drtheory.companion.core.io.Failures;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * What a module does at launch, when a game session starts (a world is joined with a player to tell) and when the session flushes its
 * records to disk. A module registers under its own key, so registering twice replaces and a module that is absent has no hook
 * to run. The host ({@code SessionHost}) fires them in registration order; one that throws does not stop the others.
 */
public final class SessionHooks {

    private record Hook(@Nullable Id owner, Runnable run) {}

    private static final Map<String, Hook> STARTED = new LinkedHashMap<>();
    private static final Map<String, Hook> FLUSH = new LinkedHashMap<>();
    private static final Map<String, Hook> LAUNCH = new LinkedHashMap<>();
    private static final Set<String> LAUNCHED = new HashSet<>();

    private static Predicate<Id> gate = id -> true;
    private static boolean launchedOnce;

    private SessionHooks() {}

    /** Says which owners' hooks run now (the host: an active module); an ownerless hook always runs. */
    public static synchronized void gate(Predicate<Id> active) {
        gate = active;
    }

    /** Sets what {@code key} does when a session starts (replacing an earlier hook). */
    public static synchronized void onStarted(String key, Runnable hook) {
        STARTED.put(key, new Hook(null, hook));
    }

    /** As {@link #onStarted(String, Runnable)}; the hook runs only while {@code owner} is active. */
    public static synchronized void onStarted(Id owner, String key, Runnable hook) {
        STARTED.put(key, new Hook(owner, hook));
    }

    /** Sets what {@code key} writes out when the session flushes (replacing an earlier hook). */
    public static synchronized void onFlush(String key, Runnable hook) {
        FLUSH.put(key, new Hook(null, hook));
    }

    /** As {@link #onFlush(String, Runnable)}; the hook runs only while {@code owner} is active. */
    public static synchronized void onFlush(Id owner, String key, Runnable hook) {
        FLUSH.put(key, new Hook(owner, hook));
    }

    /** Sets what {@code key} does once at launch, when the host has started its modules (replacing an earlier hook). */
    public static synchronized void onLaunch(String key, Runnable hook) {
        LAUNCH.put(key, new Hook(null, hook));
    }

    /**
     * As {@link #onLaunch(String, Runnable)}; the hook runs once, at launch if {@code owner} is active then, otherwise
     * when {@link #activated} says it came on (a module that was switched off at launch).
     */
    public static synchronized void onLaunch(Id owner, String key, Runnable hook) {
        LAUNCH.put(key, new Hook(owner, hook));
        LAUNCHED.remove(key);
    }

    /** Runs the launch hooks of the active owners (the composition root, once, after the host started). */
    public static void launched() {
        fire(pending(null), "launch hook");
    }

    /** {@code owner} became active after launch: runs its launch hooks that have not run yet. */
    public static void activated(Id owner) {
        fire(pending(owner), "launch hook");
    }

    /** Runs the start hooks of the active owners. */
    public static void started() {
        fire(copy(STARTED), "session start hook");
    }

    /** Runs the flush hooks of the active owners. */
    public static void flush() {
        fire(copy(FLUSH), "session flush hook");
    }

    private static synchronized Runnable[] pending(@Nullable Id only) {
        if (only == null) launchedOnce = true;
        else if (!launchedOnce) return new Runnable[0];
        List<Runnable> out = new ArrayList<>();
        for (Map.Entry<String, Hook> e : LAUNCH.entrySet()) {
            Hook h = e.getValue();
            if (only != null && !only.equals(h.owner())) continue;
            if (LAUNCHED.contains(e.getKey()) || (h.owner() != null && !gate.test(h.owner()))) continue;
            LAUNCHED.add(e.getKey());
            out.add(h.run());
        }
        return out.toArray(new Runnable[0]);
    }

    private static synchronized Runnable[] copy(Map<String, Hook> hooks) {
        List<Runnable> out = new ArrayList<>();
        for (Hook h : hooks.values()) {
            if (h.owner() == null || gate.test(h.owner())) out.add(h.run());
        }
        return out.toArray(new Runnable[0]);
    }

    private static void fire(Runnable[] all, String what) {
        for (Runnable r : all) {
            try {
                r.run();
            } catch (RuntimeException e) {
                Failures.skipped(what, e);
            }
        }
    }
}
