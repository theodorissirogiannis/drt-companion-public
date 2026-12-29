package com.drtheory.companion.feature.droprates;

import java.util.ArrayList;
import java.util.List;
import java.util.StringJoiner;

/**
 * What the open container shows: its title, its slots from 0 (the page's own 54) and whether the cursor holds nothing.
 *
 * @param title the screen title, colour codes removed
 * @param slots the container's slots in order (extra slots, the player's inventory, may follow)
 * @param cursorEmpty whether no item is on the cursor (a click that has not been answered yet leaves the clicked item there)
 */
record Snapshot(String title, List<SlotView> slots, boolean cursorEmpty) {

    /** The page's item slots are 0 to this (inclusive). */
    static final int LAST_ITEM = 44;

    Snapshot {
        slots = List.copyOf(slots);
    }

    SlotView slot(int i) {
        return i >= 0 && i < slots.size() ? slots.get(i) : SlotView.EMPTY;
    }

    /** The names, lore and dupe ids of the item slots 0..44: it changes when the page's items are made again. */
    String itemsSignature() {
        return signature(0, LAST_ITEM);
    }

    /** The names and lore of the whole page (the 54 slots): the redraw has settled when it stops changing. */
    String fullSignature() {
        return signature(0, 53);
    }

    /** The dupe ids of the items in slots 0..44 (an item without one adds ""), in slot order. */
    List<String> dupes() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i <= LAST_ITEM; i++) {
            SlotView v = slot(i);
            if (!v.empty()) out.add(v.dupe());
        }
        return out;
    }

    private String signature(int from, int to) {
        StringJoiner j = new StringJoiner("\u0001");
        for (int i = from; i <= to; i++) {
            SlotView s = slot(i);
            j.add(s.item() + "\u0002" + s.name() + "\u0002" + String.join("\u0003", s.lore()) + "\u0002" + s.dupe());
        }
        return j.toString();
    }
}
