package com.drtheory.companion.feature.droprates;

import java.util.List;

/**
 * One container slot as plain text: the item's id without namespace ({@code nether_star}), its name and its lore lines, colour codes
 * removed, and the server's unique id of the item ({@code dr:dupe}, "" when it has none). The pure rules read these, never the
 * game's stacks.
 */
record SlotView(String item, String name, List<String> lore, String dupe) {

    /** An empty slot. */
    static final SlotView EMPTY = new SlotView("air", "", List.of());

    SlotView {
        lore = List.copyOf(lore);
        dupe = dupe == null ? "" : dupe;
    }

    /** A slot whose item carries no dupe id. */
    SlotView(String item, String name, List<String> lore) {
        this(item, name, lore, "");
    }

    boolean empty() {
        return item.isEmpty() || item.equals("air");
    }
}
