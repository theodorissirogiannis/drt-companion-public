package com.drtheory.companion.feature.wiki;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Named elites page's filters: tier, weapon type, armour type (each "All" when unset, combined with AND). The data
 * has no type field, so the type comes from the vanilla item id of an elite's mythic pieces, with the names DR's
 * players use ({@link com.drtheory.companion.platform.item.HoverDrop}'s classes): shovel = Mace, hoe = Scythe.
 */
public final class EliteFilter {

    /** Weapon types in menu order; only those some elite drops are offered. */
    public static final List<String> WEAPONS = List.of("Sword", "Axe", "Mace", "Scythe", "Crossbow");

    public static final List<String> ARMOR = List.of("Helmet", "Chestplate", "Leggings", "Boots");

    /** "minecraft:copper_shovel" → "Mace"; null when the id is no weapon. */
    public static String weaponType(String id) {
        String p = path(id);
        if (p.endsWith("_sword")) return "Sword";
        if (p.endsWith("_axe")) return "Axe";
        if (p.endsWith("_shovel")) return "Mace";
        if (p.endsWith("_hoe")) return "Scythe";
        if (p.equals("bow") || p.endsWith("crossbow")) return "Crossbow"; // "bow": an item stored before bows went
        return null;
    }

    /** "minecraft:copper_boots" → "Boots"; null when the id is no armour piece. */
    public static String armorType(String id) {
        String p = path(id);
        if (p.endsWith("_helmet")) return "Helmet";
        if (p.endsWith("_chestplate")) return "Chestplate";
        if (p.endsWith("_leggings")) return "Leggings";
        if (p.endsWith("_boots")) return "Boots";
        return null;
    }

    private static String path(String id) {
        if (id == null) return "";
        int c = id.indexOf(':');
        return (c >= 0 ? id.substring(c + 1) : id).toLowerCase(Locale.ROOT);
    }

    /**
     * Whether an elite passes all three filters. tierFilter 0 = all tiers; weapon / armor null = all. An elite passes a
     * type filter when one of its items (ids given) is of that type; with no known items it fails any type filter.
     */
    public static boolean matches(int tier, List<String> itemIds, int tierFilter, String weapon, String armor) {
        if (tierFilter > 0 && tier != tierFilter) return false;
        if (weapon != null && itemIds.stream().noneMatch(i -> weapon.equals(weaponType(i)))) return false;
        if (armor != null && itemIds.stream().noneMatch(i -> armor.equals(armorType(i)))) return false;
        return true;
    }

    /** The options of a type filter: the types in {@code order} that appear in {@code ids}, in that order ("All" is the caller's null). */
    public static List<String> present(List<String> order, List<String> ids, boolean weapons) {
        List<String> out = new ArrayList<>();
        for (String t : order) {
            for (String id : ids) {
                if (t.equals(weapons ? weaponType(id) : armorType(id))) {
                    out.add(t);
                    break;
                }
            }
        }
        return out;
    }

    /** The label of the entry that clears a filter. */
    public static final String ALL = "All";
    /** Highest tier in the tier filter. */
    public static final int MAX_TIER = 5;

    /** The tier drop-down's entries: All, T1 ... T5 (entry i is tier i). */
    public static List<String> tierOptions() {
        List<String> out = new ArrayList<>();
        out.add(ALL);
        for (int t = 1; t <= MAX_TIER; t++) out.add("T" + t);
        return out;
    }

    /** A type drop-down's entries: All, then the types. */
    public static List<String> typeOptions(List<String> types) {
        List<String> out = new ArrayList<>();
        out.add(ALL);
        out.addAll(types);
        return out;
    }

    /** The entry of a type drop-down that {@code current} (null = All) selects; 0 when it is not offered. */
    public static int typeIndex(List<String> types, String current) {
        int i = current == null ? -1 : types.indexOf(current);
        return i + 1;
    }

    /** The type picked at entry {@code index} of {@link #typeOptions}: null (All) for 0 or an index out of range. */
    public static String typeAt(List<String> types, int index) {
        return index <= 0 || index > types.size() ? null : types.get(index - 1);
    }

    /** The tier picked at entry {@code index} of {@link #tierOptions}: 0 (All) when out of range. */
    public static int tierAt(int index) {
        return index < 0 || index > MAX_TIER ? 0 : index;
    }

    private EliteFilter() {}
}
