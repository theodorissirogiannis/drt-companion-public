package com.drtheory.companion.feature.map;

/**
 * The group kinds of the zoom grouping ({@link IconGroups.Spec#kind}): a group holds only identical elements, so two items
 * share a kind only when every part of it is equal. Pure.
 */
public final class GroupKinds {

    /** A chest: its type and tier; a chest whose type or tier is not known yet (pending) is a kind of its own. */
    public static String chest(String type, int tier, boolean pending) {
        return (pending ? "pending:" : "") + type + "|T" + tier;
    }

    /** A spawn area: the mob's base name, its tier and whether it is an elite (not the head: different mobs share one). */
    public static String spawn(String base, int tier, boolean elite) {
        return base + "|T" + tier + (elite ? "|elite" : "");
    }

    /** An ore vein: its ore type. */
    public static String ore(String type) {
        return type;
    }

    private GroupKinds() {}
}
