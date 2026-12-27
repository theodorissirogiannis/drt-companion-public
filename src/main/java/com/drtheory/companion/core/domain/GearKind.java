package com.drtheory.companion.core.domain;

import java.util.List;
import java.util.Locale;

/**
 * The kind of a Dungeon Realms gear piece, read from its vanilla item id: hoe = scythe, shovel and mace = polearm (DR
 * calls them glaives / polearms), crossbow, shield and the four armour slots. One table for the shops, the wiki
 * ranges, the elite filter and the hover reader.
 */
public enum GearKind {
    SWORD("Sword", true),
    AXE("Axe", true),
    SCYTHE("Scythe", true),
    POLEARM("Polearm", true),
    CROSSBOW("Crossbow", true),
    HELMET("Helmet", false),
    CHESTPLATE("Chestplate", false),
    LEGGINGS("Leggings", false),
    BOOTS("Boots", false),
    SHIELD("Shield", false);

    private final String label;
    private final boolean weapon;

    GearKind(String label, boolean weapon) {
        this.label = label;
        this.weapon = weapon;
    }

    /** "Polearm", "Chestplate", ... */
    public String label() {
        return label;
    }

    /** Whether it is a weapon (sword, axe, scythe, polearm, crossbow); armour pieces and the shield are not. */
    public boolean isWeapon() {
        return weapon;
    }

    /** Whether it is one of the four armour slots. */
    public boolean isArmour() {
        return this == HELMET || this == CHESTPLATE || this == LEGGINGS || this == BOOTS;
    }

    /** The kinds in the order the filters list them. */
    public static List<GearKind> ordered() {
        return List.of(values());
    }

    /**
     * The kind of a vanilla item id ({@code "minecraft:diamond_hoe"}, {@code "iron_shovel"}), null for any other item.
     * A bow counts as a crossbow (DR has no bows any more, so it is an item stored before they went).
     */
    public static GearKind of(String itemId) {
        if (itemId == null) return null;
        String id = itemId.toLowerCase(Locale.ROOT);
        int c = id.indexOf(':');
        if (c >= 0) id = id.substring(c + 1);
        if (id.equals("crossbow") || id.equals("bow")) return CROSSBOW;
        if (id.equals("shield")) return SHIELD;
        if (id.equals("mace") || id.endsWith("_shovel")) return POLEARM;
        if (id.endsWith("_sword")) return SWORD;
        if (id.endsWith("_axe")) return AXE;
        if (id.endsWith("_hoe")) return SCYTHE;
        if (id.endsWith("_helmet")) return HELMET;
        if (id.endsWith("_chestplate")) return CHESTPLATE;
        if (id.endsWith("_leggings")) return LEGGINGS;
        if (id.endsWith("_boots")) return BOOTS;
        return null;
    }

    /** The kind with this upper-case name ({@code "POLEARM"}); null for anything else. */
    public static GearKind parse(String name) {
        if (name == null) return null;
        for (GearKind k : values()) if (k.name().equals(name)) return k;
        return null;
    }
}
