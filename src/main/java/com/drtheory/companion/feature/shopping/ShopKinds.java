package com.drtheory.companion.feature.shopping;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What can be read about an item beyond its DR type (pure): the gear kind from the item id (sword, axe, scythe = hoe, polearm = shovel,
 * helmet, chestplate, leggings, boots, crossbow, shield), and the level, the item flags and the id out of a stored SNBT, so rows written
 * before these were kept still have them.
 */
public final class ShopKinds {

    /** The gear kinds, in the order the filters list them. */
    public static final List<ShopCatalog.Option> GEAR = List.of(
            new ShopCatalog.Option("SWORD", "Sword"),
            new ShopCatalog.Option("AXE", "Axe"),
            new ShopCatalog.Option("SCYTHE", "Scythe"),
            new ShopCatalog.Option("POLEARM", "Polearm"),
            new ShopCatalog.Option("CROSSBOW", "Crossbow"),
            new ShopCatalog.Option("HELMET", "Helmet"),
            new ShopCatalog.Option("CHESTPLATE", "Chestplate"),
            new ShopCatalog.Option("LEGGINGS", "Leggings"),
            new ShopCatalog.Option("BOOTS", "Boots"),
            new ShopCatalog.Option("SHIELD", "Shield"));

    private static final Pattern ID = Pattern.compile("id:\"(?:minecraft:)?([a-z0-9_]+)\"\\s*}?\\s*$");
    private static final Pattern LEVEL = Pattern.compile("\"dr:level\":(\\d+)");
    private static final Pattern FLAGS = Pattern.compile("\"dr:item_flags\":(\\d+)");

    /** {@code dr:item_flags} bits: 8 duplicated, 16 chaotic. */
    public static final int FLAG_DUPLICATED = 8;

    /** The gear kind of an item id ("diamond_hoe" -> SCYTHE), or null when it is none of them. */
    public static String gearKind(String itemId) {
        if (itemId == null) return null;
        String id = itemId.contains(":") ? itemId.substring(itemId.indexOf(':') + 1) : itemId;
        if (id.equals("crossbow") || id.equals("bow"))
            return "CROSSBOW"; // DR has no bows any more: an old row's bow is a crossbow
        if (id.equals("shield")) return "SHIELD";
        if (id.endsWith("_sword")) return "SWORD";
        if (id.endsWith("_axe")) return "AXE";
        if (id.endsWith("_hoe")) return "SCYTHE";
        if (id.endsWith("_shovel")) return "POLEARM";
        if (id.endsWith("_helmet")) return "HELMET";
        if (id.endsWith("_chestplate")) return "CHESTPLATE";
        if (id.endsWith("_leggings")) return "LEGGINGS";
        if (id.endsWith("_boots")) return "BOOTS";
        return null;
    }

    /** A stored kind, subtype or tablet type from before bows went: BOW -> CROSSBOW, BOW_EPIC -> CROSSBOW_EPIC; anything else unchanged. */
    public static String current(String stored) {
        if (stored == null) return null;
        return switch (stored) {
            case "BOW" -> "CROSSBOW";
            case "BOW_EPIC" -> "CROSSBOW_EPIC";
            default -> stored;
        };
    }

    /** The label of a gear kind id; the id itself when unknown. */
    public static String gearLabel(String kind) {
        for (ShopCatalog.Option o : GEAR) if (o.id().equals(kind)) return o.label();
        return kind;
    }

    /** The item id at the end of a stored SNBT ({@code id:"minecraft:iron_sword"}), or null. */
    public static String itemIdOf(String snbt) {
        if (snbt == null) return null;
        Matcher m = ID.matcher(snbt);
        return m.find() ? m.group(1) : null;
    }

    /** {@code dr:level} of a stored SNBT, 0 when it has none. */
    public static int levelOf(String snbt) {
        if (snbt == null) return 0;
        Matcher m = LEVEL.matcher(snbt);
        return m.find() ? Integer.parseInt(m.group(1)) : 0;
    }

    /** Whether a stored SNBT's {@code dr:item_flags} has the duplicated bit. */
    public static boolean duplicatedIn(String snbt) {
        if (snbt == null) return false;
        Matcher m = FLAGS.matcher(snbt);
        return m.find() && (Long.parseLong(m.group(1)) & FLAG_DUPLICATED) != 0;
    }

    /** Whether the category's items have a level and a gear kind (gear and elite drops) or a level (artifacts). */
    public static boolean hasLevel(ShopCategory c) {
        return c == ShopCategory.GEAR || c == ShopCategory.ELITE_DROPS || c == ShopCategory.ARTIFACTS;
    }

    public static boolean hasGearKind(ShopCategory c) {
        return c == ShopCategory.GEAR || c == ShopCategory.ELITE_DROPS;
    }

    private ShopKinds() {}
}
