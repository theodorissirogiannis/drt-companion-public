package com.drtheory.companion.core.config;

import java.util.Set;
import java.util.function.Predicate;

/**
 * Modules the session holds off whatever the file says: safe mode (all of them) and a bisect step (a group). The switches in
 * {@code config/drtcompanion.json} are never changed by it; {@link ModuleSwitches#enabled} and the module-gated settings read
 * it, so a module held off contributes nothing (item protection included: switched off, nothing is refused).
 */
public final class ModuleOverlay {

    private static volatile Predicate<String> off = id -> false;

    private ModuleOverlay() {}

    /** Whether the module with this id string ({@code drtcompanion:map}) is held off now. */
    public static boolean off(String id) {
        return off.test(id);
    }

    /** Holds every module off (safe mode). */
    public static void holdAll() {
        off = id -> true;
    }

    /** Holds exactly these modules off. */
    public static void hold(Set<String> ids) {
        Set<String> copy = Set.copyOf(ids);
        off = copy::contains;
    }

    /** Holds nothing off. */
    public static void clear() {
        off = id -> false;
    }
}
