package com.drtheory.companion.feature.capture.drops;

import com.drtheory.companion.core.domain.stats.LootFacts;
import com.drtheory.companion.core.domain.stats.LootOutcomes;
import com.drtheory.companion.feature.capture.StatsFacts;
import com.drtheory.companion.platform.item.ItemRecord;
import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * Mining / fishing finds: "YOU FOUND SOME TREASURE! -- Orb of Alteration" / "YOU FOUND SOME JUNK! -- Lesser Elixir…".
 * The item is put straight into the inventory a moment later (source "server"); InventoryWatcher claims it here so it
 * is tagged as a treasure / junk find instead of counting as a mob drop.
 */
final class FoundItems {

    private static final class Mark {
        final String name, label;
        final long t;

        Mark(String name, String label, long t) {
            this.name = name;
            this.label = label;
            this.t = t;
        }
    }

    private static final ArrayDeque<Mark> MARKS = new ArrayDeque<>();

    static void mark(String itemName, String label) {
        MARKS.addLast(new Mark(itemName.toLowerCase(Locale.ROOT), label, System.currentTimeMillis()));
        while (MARKS.size() > 20) MARKS.removeFirst();
    }

    /** The find label ("mining treasure", "fishing junk") for an item gained now, or null. Matches by name within 5 s. */
    static String claim(ItemRecord item) {
        long now = System.currentTimeMillis();
        String n = item.cleanName().toLowerCase(Locale.ROOT);
        Iterator<Mark> it = MARKS.iterator();
        while (it.hasNext()) {
            Mark m = it.next();
            if (now - m.t > 5000L) {
                it.remove();
                continue;
            }
            if (n.equals(m.name) || n.contains(m.name) || m.name.contains(n)) {
                it.remove();
                if (m.label.endsWith(" treasure") && LootOutcomes.professionReward(m.name, List.of()) == null) {
                    String reward = LootOutcomes.professionReward(item.cleanName(), item.lore);
                    if (reward != null)
                        StatsFacts.publish(new LootFacts.ProfessionTreasure(
                                now,
                                m.label.startsWith("fishing") ? LootFacts.Activity.FISHING : LootFacts.Activity.MINING,
                                reward));
                }
                return m.label;
            }
        }
        return null;
    }

    static void reset() {
        MARKS.clear();
    }

    private FoundItems() {}
}
