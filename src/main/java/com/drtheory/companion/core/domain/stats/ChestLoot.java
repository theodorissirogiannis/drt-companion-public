package com.drtheory.companion.core.domain.stats;

import com.drtheory.companion.core.domain.ItemKind;
import com.drtheory.companion.core.domain.ItemTypes;

/** Which dropped items count as a chest's loot: the ones a chest holds, lying next to it (pure). */
public final class ChestLoot {

    /** How close to the chest the item entity must be, blocks. */
    public static final double MAX_DISTANCE = 1.5;

    private ChestLoot() {}

    /** Whether an item of {@code dr:type} {@code drType} at {@code distanceToChest} blocks is the chest's loot. */
    public static boolean isChestLoot(String drType, double distanceToChest) {
        return distanceToChest <= MAX_DISTANCE && isChestItem(drType);
    }

    /** The items a chest holds: potions, Orbs of Alteration, enchant scrolls and gem pouches. */
    public static boolean isChestItem(String drType) {
        if (ItemTypes.ALTERATION_ORB.equals(drType)) return true;
        ItemKind k = ItemKind.of(drType);
        return k == ItemKind.POTION || k == ItemKind.ENCHANT_SCROLL || k == ItemKind.GEM_POUCH;
    }
}
