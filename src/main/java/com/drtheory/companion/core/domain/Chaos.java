package com.drtheory.companion.core.domain;

import com.drtheory.companion.core.text.Strip;
import java.util.List;

/**
 * Whether an item was chaosed (an Orb of Chaos used on it). DR sets bit 16 of {@code dr:item_flags}, but some chaosed items carry
 * only the dark red lore line "Chaotic" and no flag (a hovered item, Ruby's Lucky Bonk; owner's report, 2026-12-24). Shared by the
 * upgrade preview, the enchant streak and the shops. Pure.
 */
public final class Chaos {

    /** The {@code dr:item_flags} bit of a chaosed item. */
    public static final int FLAG = ItemFlags.CHAOS;

    private Chaos() {}

    /** Whether {@code flags} has the chaos bit. */
    public static boolean flagged(int flags) {
        return ItemFlags.has(flags, FLAG);
    }

    /** Whether one of the tooltip or lore lines is exactly "Chaotic" (colour codes and spaces aside). */
    public static boolean loreLine(List<String> lines) {
        for (String l : lines) if (Strip.strip(l).trim().equals("Chaotic")) return true;
        return false;
    }

    /** The flag or the lore line. */
    public static boolean chaosed(int flags, List<String> lines) {
        return flagged(flags) || loreLine(lines);
    }
}
