package com.drtheory.companion.core.domain;

/** What a Dungeon Realms item is, as far as the run counters and the drop log tell items apart (from its {@code dr:type}). */
public enum ItemKind {
    /** Weapons, armour, crossbows, off-hands, artifacts and trinkets. */
    GEAR,
    ORB,
    GEM,
    GEM_NOTE,
    ORE,
    FISH,
    TABLET,
    ENCHANT_SCROLL,
    POTION,
    GEM_POUCH,
    KEY_FRAGMENT,
    RIFT_FRAGMENT,
    CLUE_SCROLL,
    SCRAP,
    PICKAXE,
    FISHING_TOOL,
    /** Every other type: counted under its own {@code dr:type}. */
    OTHER;

    /** The kind of a {@code dr:type}; {@link #OTHER} for null and every type that is none of the listed. */
    public static ItemKind of(String drType) {
        if (drType == null) return OTHER;
        if (drType.endsWith("_ORB")) return ORB;
        if (drType.startsWith("SCROLL_")) return ENCHANT_SCROLL;
        return switch (drType) {
            // "BOW" only reads a type stored before DR dropped bows (a crossbow now)
            case "WEAPON", "ARMOR", "BOW", "CROSSBOW", "OFFHAND", "WEAPON_ARTIFACT", "TRINKET" -> GEAR;
            case "GEM" -> GEM;
            case "GEM_NOTE" -> GEM_NOTE;
            case "ORE" -> ORE;
            case "FISH" -> FISH;
            case "TABLET" -> TABLET;
            case "POTION" -> POTION;
            case "GEM_POUCH" -> GEM_POUCH;
            case "DUNGEON_KEY_FRAGMENT" -> KEY_FRAGMENT;
            case "RIFT_FRAGMENT" -> RIFT_FRAGMENT;
            case "CLUE_SCROLL" -> CLUE_SCROLL;
            case "SCRAP" -> SCRAP;
            case "PICKAXE" -> PICKAXE;
            case "FISHING_ROD", "FISHING_SPEAR" -> FISHING_TOOL;
            default -> OTHER;
        };
    }

    /** Whether the {@code dr:type} is a profession tool (pickaxe, fishing rod or spear), not a weapon. */
    public static boolean isTool(String drType) {
        ItemKind k = of(drType);
        return k == PICKAXE || k == FISHING_TOOL;
    }

    /** Weapons, crossbows and armour: the gear the drop counter counts (off-hands, artifacts and trinkets are not). */
    public static boolean isDropGear(String drType) {
        return switch (drType == null ? "" : drType) {
            case "WEAPON", "ARMOR", "BOW", "CROSSBOW" -> true;
            default -> false;
        };
    }

    /** Ability artifacts: they count as drops too (the equipped one is excluded by the counter). */
    public static boolean isDropArtifact(String drType) {
        return "WEAPON_ARTIFACT".equals(drType);
    }
}
