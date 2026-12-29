package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.feature.map.obs.spawns.api.SpawnArea;
import java.util.Locale;
import java.util.Map;

/**
 * Tells the webapp's two elite kinds apart in the observed spawn areas: a <b>named elite</b> is an elite whose name is one of the
 * mod's named elites ({@code CompanionConfig.namedElites()}); every other elite is a plain <b>elite</b>. Pure (no Minecraft types).
 */
public final class EliteKinds {

    /** Whether the area's mob is a named elite, bold plate or not: its base name, or any full name seen in it, is in the named set (case-insensitive). */
    public static boolean isNamed(SpawnArea a, Map<String, Integer> named) {
        if (named.isEmpty()) return false; // (a named elite whose plate is not bold is one all the same)
        if (has(named, a.base())) return true;
        for (String n : a.names().keySet()) if (has(named, n)) return true;
        return false;
    }

    /** An elite spawn area that is not a named elite: the "Elites" kind. */
    public static boolean isPlainElite(SpawnArea a, Map<String, Integer> named) {
        return a.elite() && !isNamed(a, named);
    }

    private static boolean has(Map<String, Integer> named, String name) {
        if (name == null) return false;
        if (named.containsKey(name)) return true;
        String n = name.trim().toLowerCase(Locale.ROOT);
        for (String k : named.keySet()) if (k.trim().toLowerCase(Locale.ROOT).equals(n)) return true;
        return false;
    }

    private EliteKinds() {}
}
