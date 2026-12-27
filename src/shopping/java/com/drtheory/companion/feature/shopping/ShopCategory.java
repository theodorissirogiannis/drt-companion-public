package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.core.domain.ItemTypes;
import java.util.Set;

/** The owner's list of what a shop item can be, each mapped to its {@code dr:type} values. */
public enum ShopCategory {
    ORES("Ores", "ORE"),
    FISH("Fish", "FISH"),
    GEAR("Gear", "WEAPON", "ARMOR", "CROSSBOW", "OFFHAND"),
    /** Same {@code dr:type}s as {@link #GEAR}, told apart by a named elite's {@code dr:custom_set} with mythic >= 1. */
    ELITE_DROPS("Named elite drops"),
    ARTIFACTS("Ability artifacts", "WEAPON_ARTIFACT"),
    TABLETS("Fated tablets", "TABLET"),
    TRINKETS("Trinkets", "TRINKET"),
    ORBS(
            "Orbs",
            ItemTypes.ALTERATION_ORB,
            ItemTypes.AUGMENT_ORB,
            ItemTypes.CHAOS_ORB,
            ItemTypes.NULLIFY_ORB,
            ItemTypes.DUPE_ORB,
            ItemTypes.WISDOM_ORB,
            ItemTypes.TRANSCENDENT_ORB,
            ItemTypes.DIVINE_ORB,
            ItemTypes.REFORGING_ORB,
            ItemTypes.FLIGHT_ORB),
    SCROLLS("Scrolls", ItemTypes.SCROLL_WEAPON, ItemTypes.SCROLL_ARMOR, ItemTypes.PROTECTION_SCROLL),
    FOOD_POTIONS("Food & potions", "FOOD", "RATIONS", "POTION", "LINGERING_POTION"),
    PROFESSIONS("Professions", "PICKAXE", "FISHING_SPEAR"),
    RIFT_INFERNAL("Rift & infernal", "RIFT_FRAGMENT", "RIFT_STONE", "VOID_BEACON", "INFERNAL_BEACON", "INFERNAL_AURA"),
    TREASURE_SCROLLS("Treasure scrolls", "CLUE_SCROLL"),
    GEM_POUCHES("Gem pouches", "GEM_POUCH"),
    SCRAPS("Scraps", "SCRAP"),
    AFFIXES("Affixes", "AFFIX");

    public final String label;
    private final Set<String> types;

    ShopCategory(String label, String... types) {
        this.label = label;
        this.types = Set.of(types);
    }

    /** The {@code dr:type} values of this category (empty for {@link #ELITE_DROPS}, which shares Gear's). */
    public Set<String> types() {
        return types;
    }

    /** True for the equipment types ({@link #GEAR} / {@link #ELITE_DROPS}). */
    public static boolean isGearType(String drType) {
        return GEAR.types.contains(drType);
    }

    /** The category of a {@code dr:type}; equipment maps to {@link #GEAR} (the item's elite makes it ELITE_DROPS). Null for an unknown type. */
    public static ShopCategory of(String drType) {
        if (drType == null) return null;
        for (ShopCategory c : values()) if (c.types.contains(drType)) return c;
        return drType.endsWith("_ORB") ? ORBS : null;
    }

    /** Parses a stored name; null when unknown. */
    public static ShopCategory byName(String name) {
        try {
            return name == null ? null : valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
