package com.drtheory.companion.feature.capture.dungeon.api;

import java.util.Collection;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Names of the runs the mod starts by itself when you enter a dungeon: the dungeon's name and an incremental number, "Bandit Trove #1",
 * "Bandit Trove #2" ... The number continues from the run names on disk (run_names.json), so it is not reset per session. Pure.
 */
public final class DungeonRunNames {

    /** The next name for {@code dungeon} given every run name there is: one more than the highest "<dungeon> #n" (case-insensitive), 1 for none. */
    public static String next(String dungeon, Collection<String> existing) {
        String d = dungeon == null ? "" : dungeon.trim();
        int max = 0;
        if (existing != null) for (String n : existing) max = Math.max(max, numberOf(d, n));
        return d + " #" + (max + 1);
    }

    /** The n of "<dungeon> #n" (case-insensitive, spaces collapsed), 0 when the name is anything else. */
    public static int numberOf(String dungeon, String name) {
        if (dungeon == null || name == null) return 0;
        Matcher m = Pattern.compile("^" + Pattern.quote(dungeon.trim()) + " #(\\d{1,6})$", Pattern.CASE_INSENSITIVE)
                .matcher(name.trim().replaceAll("\\s+", " "));
        return m.matches() ? Integer.parseInt(m.group(1)) : 0;
    }

    private DungeonRunNames() {}
}
