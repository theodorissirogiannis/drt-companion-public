package com.drtheory.companion.feature.hud;

import org.jspecify.annotations.Nullable;

/** Which inventory items the potion and fish counters count, by DR's item type ({@code dr:type}). Pure. */
public final class SupplyRule {

    private SupplyRule() {}

    /** A potion: DR type {@code POTION} (singular and splash alike). */
    public static boolean potion(@Nullable String type) {
        return "POTION".equals(type);
    }

    /**
     * A raw fish: DR type {@code FISH} on a {@code minecraft:cod} item ({@code rawItem}). Grilled fish are {@code minecraft:cooked_cod}
     * and are not counted; a raw fish of Luck (item find) or of Agility (cooldown) is.
     */
    public static boolean rawFish(@Nullable String type, boolean rawItem) {
        return "FISH".equals(type) && rawItem;
    }
}
