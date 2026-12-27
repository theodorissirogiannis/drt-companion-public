package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.api.v0.ui.UiNode;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The orbing panel's extension point for the maintainer orb tools (the {@code orbtools} module, which requires this one). The
 * module installs a {@link Tools} once at registration; until then, and in a jar without the module, there is no Sample page and
 * nothing here is reached. Orbing reads the tools only through this class and never names the module.
 */
public final class OrbToolsHook {

    /**
     * One bonus or roll line of an item: the type ({@code accuracy}), the shown value and the range of the lore's
     * {@code (lo-hi)}; NaN where the lore shows none. {@code part} is 0 or 1 for the low and high roll of a min-max line, -1 for a
     * single roll.
     */
    public record Entry(String type, double value, double lo, double hi, int part) {}

    /** The marked item's facts: the planner kind ({@code SWORD}), tier, rarity, level, mythic, the enchant level. */
    public record Item(String kind, int tier, String rarity, int level, boolean mythic, int enchant) {}

    /**
     * One orb used in a sample run: {@code orb} ({@code ALTERATION}, {@code REFORGE}, {@code DIVINITY}), the item, the Enchanter
     * minimum in force (percent; 0 for none and for Alteration), the run's id, the index {@code n} in the run (from 1) and the
     * lines before and after.
     */
    public record Sample(
            long t, String orb, Item item, int minPct, long session, int n, List<Entry> before, List<Entry> after) {}

    /** The module's side. */
    public interface Tools {
        /** The Sample page's body (below the shared header): orb choice, count, start / stop, progress and the summary. */
        List<UiNode> page();

        /** A button of the page, by its key; false for a key the page does not have. */
        boolean press(String key);

        /** Records one result (called on the client thread; the module writes it off it). */
        void record(Sample sample);
    }

    private static volatile @Nullable Tools tools;

    private OrbToolsHook() {}

    /** Installs the tools (the {@code orbtools} module); {@code null} removes them (tests). */
    public static void install(@Nullable Tools t) {
        tools = t;
    }

    /** Whether the module is in the jar and registered. */
    public static boolean installed() {
        return tools != null;
    }

    static List<UiNode> page() {
        Tools t = tools;
        return t == null ? List.of() : t.page();
    }

    static boolean press(String key) {
        Tools t = tools;
        return t != null && t.press(key);
    }

    static void record(Sample s) {
        Tools t = tools;
        if (t != null) t.record(s);
    }
}
