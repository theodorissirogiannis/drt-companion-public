package com.drtheory.companion.core.domain;

import java.util.List;

/**
 * The dungeon the player is in, as chat named it ("[Dungeon] You have entered Bandit Trove."): its name, its tier, when it was entered, the
 * modifiers chat listed and whether it is completed. Immutable; the dungeon tracker writes a new one when chat adds something and the
 * kill watch, the T5 helper and the map read it, whether or not the run module records. Pure.
 *
 * @param name       the dungeon's name as chat gave it
 * @param enteredAt  epoch milliseconds when chat announced it
 * @param modifiers  the modifier lines, in chat order
 * @param completed  the boss is dead ("Dungeon Complete!" or the group line)
 */
public record CurrentDungeon(String name, long enteredAt, List<String> modifiers, boolean completed) {

    public CurrentDungeon {
        modifiers = List.copyOf(modifiers);
    }

    /** The dungeon's tier (1 to 5), 0 for a name that is not a known dungeon. */
    public int tier() {
        return DungeonTiers.of(name);
    }
}
