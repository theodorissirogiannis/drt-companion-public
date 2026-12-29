package com.drtheory.companion.feature.droprates;

import com.drtheory.companion.core.text.ItemName;
import com.drtheory.companion.core.text.Strip;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The rule for a redraw to be counted: the Rarity setting says RANDOM, the page and the tier are the run's, the page holds the
 * item count it held at the start and every item's "Rarity [Lv N]" line carries the level of the level item. Anything else is
 * skipped with a reason, so a fixed-rarity redraw (every item COMMON) or a half-sent page never enters the totals.
 */
final class Redraw {

    static final String NO_PAGE = "not a rolled page";
    static final String PAGE_CHANGED = "page changed";
    static final String NOT_RANDOM = "Rarity is not RANDOM";
    static final String TIER_CHANGED = "tier changed";
    static final String PARTIAL = "partial redraw";
    static final String LEVEL_MISMATCH = "item level differs from the level item";
    static final String REPEATED = "an item was already counted";

    private Redraw() {}

    /** What the run started on. */
    record Start(String title, int tier, int itemCount) {}

    /**
     * The verdict: {@code skip} is null for a counted redraw, which carries the item rarities and dupe ids ("" for an item
     * without one) in slot order.
     */
    record Result(@Nullable String skip, List<String> rarities, List<String> dupes) {
        boolean counted() {
            return skip == null;
        }

        /** Whether more than one item and every one of the same rarity (counted, but logged). */
        boolean uniform() {
            return rarities.size() > 1 && rarities.stream().distinct().count() == 1;
        }
    }

    /** Judges the settled page {@code s} against the run's start. */
    static Result check(Start start, Snapshot s) {
        Page p = Page.detect(s);
        if (p == null) return skip(NO_PAGE);
        if (!Strip.strip(s.title()).trim().equals(start.title())) return skip(PAGE_CHANGED);
        if (!p.random()) return skip(NOT_RANDOM);
        if (p.tier() != start.tier()) return skip(TIER_CHANGED);
        List<String> out = new ArrayList<>();
        List<String> dupes = new ArrayList<>();
        for (int i = 0; i <= Snapshot.LAST_ITEM; i++) {
            SlotView v = s.slot(i);
            if (v.empty()) continue;
            ItemName n = rarityLine(v);
            if (n == null) return skip(PARTIAL);
            if (n.level() != p.level()) return skip(LEVEL_MISMATCH);
            out.add(n.id());
            dupes.add(v.dupe());
        }
        if (out.size() != start.itemCount()) return skip(PARTIAL);
        return new Result(null, List.copyOf(out), List.copyOf(dupes));
    }

    /**
     * Whether every item of the page carries a dupe id and none of them is in {@code before} (the ids the page showed before the
     * click): the server has sent the whole new set of items.
     */
    static boolean allNew(Snapshot s, Set<String> before) {
        List<String> d = s.dupes();
        if (d.isEmpty()) return false;
        for (String id : d) if (id.isEmpty() || before.contains(id)) return false;
        return true;
    }

    /** The item's rarity line ("Epic [Lv 81]"), or null when its lore has none. */
    static @Nullable ItemName rarityLine(SlotView v) {
        for (String line : v.lore()) {
            ItemName n = ItemName.exact(Strip.strip(line));
            if (n != null && n.level() > 0) return n;
        }
        return null;
    }

    /** How many item slots hold an item. */
    static int itemCount(Snapshot s) {
        int n = 0;
        for (int i = 0; i <= Snapshot.LAST_ITEM; i++) if (!s.slot(i).empty()) n++;
        return n;
    }

    private static Result skip(String reason) {
        return new Result(reason, List.of(), List.of());
    }
}
