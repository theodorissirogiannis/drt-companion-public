package com.drtheory.companion.feature.map.obs;

import com.drtheory.companion.core.text.Strip;
import java.util.Locale;
import java.util.Map;

/** Named-elite names ({@code CompanionConfig.namedElites()}) as the map reads them from a mob's plate. Pure. */
public final class NamedElites {

    /** The set's own spelling of {@code name} when it is a named elite (whole name, case-insensitive, colour codes ignored), else null. */
    public static String match(Map<String, Integer> named, String name) {
        if (name == null || named == null || named.isEmpty()) return null;
        String n = Strip.strip(name).trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        if (n.isEmpty()) return null;
        for (String k : named.keySet()) if (k.trim().toLowerCase(Locale.ROOT).equals(n)) return k;
        return null;
    }

    private NamedElites() {}
}
