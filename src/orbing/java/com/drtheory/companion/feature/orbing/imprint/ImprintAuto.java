package com.drtheory.companion.feature.orbing.imprint;

import com.drtheory.companion.feature.orbing.PlanItemReader;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * The pure decisions of the hands-free Enchanter: which item the pick page should open, which line to imprint and whether
 * the run may start or the imprint may be removed by itself. It never decides on anything but the expected item.
 */
final class ImprintAuto {

    /** What to do at the Enchanter: {@code remove} the imprint, or imprint towards {@code line}. */
    record Wish(boolean remove, String line) {
        static Wish imprint(String line) {
            return new Wish(false, line);
        }

        static Wish removal() {
            return new Wish(true, "");
        }
    }

    /**
     * What to do for the marked item with lines {@code lines}: the planner's wait wins (its imprint line, or the removal);
     * else the planner's chosen line, else the first wanted line the item has. Null when there is nothing to do.
     *
     * @param planWait "imprint", "remove" or null: what a paused planner run waits for
     * @param planLine the line the plan decided to imprint (null for none)
     */
    static @Nullable Wish wish(
            PlanItemReader.Gear g, @Nullable String planWait, @Nullable String planLine, List<String> wanted) {
        if ("remove".equals(planWait)) return g.imprinted() == null ? null : Wish.removal();
        String line = lineFor(g.lines(), planLine, wanted);
        if (line.isEmpty() || line.equals(g.imprinted())) return null;
        return Wish.imprint(line);
    }

    /** The plan's line when the item has it, else the first wanted line the item has, else "". */
    static String lineFor(List<String> itemLines, @Nullable String planLine, List<String> wanted) {
        if (planLine != null && itemLines.contains(planLine)) return planLine;
        for (String w : wanted) if (itemLines.contains(w)) return w;
        return "";
    }

    /** One clickable of the pick page: the first line of its hover (the item's name) and its key. */
    record Pick(String name, String key) {}

    /** The key of the pick button for the item called {@code name}; null unless exactly one button matches. */
    static @Nullable String pickKey(List<Pick> picks, String name) {
        String want = norm(name);
        if (want.isEmpty()) return null;
        String found = null;
        for (Pick p : picks) {
            if (!norm(p.name()).equals(want)) continue;
            if (found != null && !found.equals(p.key())) return null; // two items by that name: ambiguous
            found = p.key();
        }
        return found;
    }

    private static String norm(String s) {
        return s == null ? "" : s.replaceAll("§.", "").trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Whether the hands-free step may click now.
     *
     * @param partOn the Settings switch
     * @param attempted this Enchanter visit already clicked this step (a Stop is never undone)
     * @param shownKey the item the dialog shows ("" on the pick page)
     * @param expectedKey the marked item's key
     */
    static boolean mayAct(boolean partOn, boolean runRunning, boolean attempted, String shownKey, String expectedKey) {
        return partOn && !runRunning && !attempted && !expectedKey.isEmpty() && shownKey.equals(expectedKey);
    }

    private ImprintAuto() {}
}
