package com.drtheory.companion.feature.capture;

import java.util.ArrayDeque;
import java.util.Iterator;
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
    static String claim(String cleanName) {
        long now = System.currentTimeMillis();
        String n = cleanName.toLowerCase(Locale.ROOT);
        Iterator<Mark> it = MARKS.iterator();
        while (it.hasNext()) {
            Mark m = it.next();
            if (now - m.t > 5000L) {
                it.remove();
                continue;
            }
            if (n.equals(m.name) || n.contains(m.name) || m.name.contains(n)) {
                it.remove();
                return m.label;
            }
        }
        return null;
    }

    private FoundItems() {}
}
