package com.drtheory.companion.core.domain.upgrade;

import java.util.List;

/**
 * What an upgrade attempt reads off an item: its kind ({@code dr:type}), tier and rarity, the enchant level, whether a protection scroll
 * is on it, the {@code dr:item_flags}, the item level ({@code dr:level}), {@code dr:mythic} and the clean lore lines.
 */
public record UpgradeItem(
        String type,
        int tier,
        String rarity,
        int level,
        boolean protectedItem,
        int flags,
        int itemLevel,
        int mythic,
        List<String> lore) {

    public UpgradeItem {
        type = type == null ? "" : type;
        rarity = rarity == null ? "" : rarity;
        lore = lore == null ? List.of() : List.copyOf(lore);
    }

    /** An item without a known item level or mythic tag. */
    public UpgradeItem(
            String type, int tier, String rarity, int level, boolean protectedItem, int flags, List<String> lore) {
        this(type, tier, rarity, level, protectedItem, flags, 0, 0, lore);
    }
}
