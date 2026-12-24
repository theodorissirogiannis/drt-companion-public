package com.drtheory.companion.feature.capture.parse;

import com.drtheory.companion.core.domain.ItemKind;

/**
 * Translator for the item vocabulary: the server's {@code dr:type} strings and the words of an item's origin and
 * material become {@link ItemKind} and plain values, so the run counters and the inventory readers never compare them.
 */
public final class ItemRules {

    private ItemRules() {}

    /** The kind of a {@code dr:type}. */
    public static ItemKind kind(String drType) {
        return ItemKind.of(drType);
    }

    /** True for equipment: the types whose drops are tiered and rarity-graded. */
    public static boolean isGear(String drType) {
        return kind(drType) == ItemKind.GEAR;
    }

    /** The form of a potion by its vanilla item id: {@code splash}, {@code lingering} or {@code normal}. */
    public static String potionForm(String itemId) {
        return itemId.contains("splash") ? "splash" : itemId.contains("lingering") ? "lingering" : "normal";
    }

    /** A clue scroll's origin ("Fishing" for a spear catch) says it came from fishing rather than from a mob. */
    public static boolean originIsFishing(String origin) {
        return origin != null && origin.startsWith("Fishing");
    }

    /** The two top rarities, which are counted apart as mythic drops. */
    public static boolean isMythic(String rarity) {
        return "MYTHIC".equals(rarity) || "RED_MYTHIC".equals(rarity);
    }

    /**
     * An origin category ("Monster Drop", or "Reward" for elite and special mobs) of an item generated for its owner by
     * a mob.
     */
    public static boolean isMobDrop(String originCategory) {
        return "Monster Drop".equals(originCategory) || "Reward".equals(originCategory);
    }
}
