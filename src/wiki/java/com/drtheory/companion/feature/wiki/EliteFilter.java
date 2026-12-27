package com.drtheory.companion.feature.wiki;

import com.drtheory.companion.core.domain.GearKind;
import java.util.ArrayList;
import java.util.List;

/**
 * The Named elites page's filters: tier, weapon type, armour type (each "All" when unset, combined with AND). The data
 * has no type field, so the type comes from the vanilla item id of an elite's mythic pieces, with the names DR's
 * players use ({@link com.drtheory.companion.platform.item.HoverDrop}'s classes): shovel = Polearm, hoe = Scythe.
 */
public final class EliteFilter {

    /** Weapon types in menu order; only those some elite drops are offered. */
    public static final List<String> WEAPONS = List.of(
            GearKind.SWORD.label(),
            GearKind.AXE.label(),
            GearKind.POLEARM.label(),
            GearKind.SCYTHE.label(),
            GearKind.CROSSBOW.label());

    public static final List<String> ARMOR = List.of(
            GearKind.HELMET.label(), GearKind.CHESTPLATE.label(), GearKind.LEGGINGS.label(), GearKind.BOOTS.label());

    /** "minecraft:copper_shovel" → "Polearm"; null when the id is no weapon. */
    public static String weaponType(String id) {
        GearKind k = GearKind.of(id);
        return k != null && k.isWeapon() ? k.label() : null;
    }

    /** "minecraft:copper_boots" → "Boots"; null when the id is no armour piece. */
    public static String armorType(String id) {
        GearKind k = GearKind.of(id);
        return k != null && k.isArmour() ? k.label() : null;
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
