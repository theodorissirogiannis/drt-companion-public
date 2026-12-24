package com.drtheory.companion.core.wipe;

import com.drtheory.companion.core.io.Failures;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What a module that keeps its records in memory does after a wipe restore moved data files under it: the host calls
 * {@link #fire()} when the restore is done, and each module's hook reads its files again. A module registers under its
 * own key, so registering twice replaces and a module that is absent has no hook to run.
 */
public final class WipeReloads {

    private static final Map<String, Runnable> HOOKS = new LinkedHashMap<>();

    private WipeReloads() {}

    /** Sets the hook of {@code key} (replacing an earlier one). */
    public static synchronized void register(String key, Runnable reload) {
        HOOKS.put(key, reload);
    }

    /** How many hooks are registered (the wiring test). */
    public static synchronized int count() {
        return HOOKS.size();
    }

    /** Runs every hook in registration order; one that throws does not stop the others. */
    public static void fire() {
        Runnable[] all;
        synchronized (WipeReloads.class) {
            all = HOOKS.values().toArray(new Runnable[0]);
        }
        for (Runnable r : all) {
            try {
                r.run();
            } catch (RuntimeException e) {
                Failures.skipped("wipe reload hook", e);
            }
        }
    }
}
