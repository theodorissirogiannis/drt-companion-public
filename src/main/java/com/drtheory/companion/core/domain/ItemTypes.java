package com.drtheory.companion.core.domain;

import com.drtheory.companion.core.domain.world.WorldCatalog;
import com.google.gson.JsonObject;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Dungeon Realms item type ids ({@code dr:type}) and affix ids ({@code dr:affix_type}) the mod names, in one place
 * (pure): the orb and scroll types, which types are applied by dropping them on an item, and which affix converts which
 * family or class attribute. Display names come from the bundled wiki data ({@code affixes}), not from literals.
 */
public final class ItemTypes {

    /** The {@code dr:type} of an ore. */
    public static final String ORE = "ORE";

    public static final String ALTERATION_ORB = "ALTERATION_ORB";
    public static final String AUGMENT_ORB = "AUGMENT_ORB";
    public static final String CHAOS_ORB = "CHAOS_ORB";
    public static final String NULLIFY_ORB = "NULLIFY_ORB";
    public static final String DUPE_ORB = "DUPE_ORB";
    public static final String WISDOM_ORB = "WISDOM_ORB";
    public static final String TRANSCENDENT_ORB = "TRANSCENDENT_ORB";
    public static final String DIVINE_ORB = "DIVINE_ORB";
    public static final String REFORGING_ORB = "REFORGING_ORB";
    public static final String FLIGHT_ORB = "FLIGHT_ORB";
    public static final String AFFIX = "AFFIX";
    public static final String GREATER_NULLIFICATION = "GREATER_NULLIFICATION";
    public static final String SCROLL_WEAPON = "SCROLL_WEAPON";
    public static final String SCROLL_ARMOR = "SCROLL_ARMOR";
    public static final String PROTECTION_SCROLL = "PROTECTION_SCROLL";

    private static final Map<String, String> FAMILY_AFFIX = Map.of(
            "vs", "POLARIC_ALTERATION",
            "defence", "UNWAVERING_ALTERATION",
            "find", "ALLURING_ALTERATION",
            "element", "PRISMATIC_ALTERATION");

    private static final Map<String, String> CLASS_AFFIX = Map.of(
            "strength", "WARRIOR_ALTERATION",
            "dexterity", "ROGUE_ALTERATION",
            "intellect", "REAVER_ALTERATION",
            "vitality", "PALADIN_ALTERATION");

    /** The class affixes (the Proficient ones), in the order the planner shows them. */
    public static final List<String> CLASS_AFFIXES =
            List.of("WARRIOR_ALTERATION", "ROGUE_ALTERATION", "REAVER_ALTERATION", "PALADIN_ALTERATION");

    /** Every end-step affix: the four family affixes, then the class ones. */
    public static final List<String> END_STEP_AFFIXES = List.of(
            "POLARIC_ALTERATION",
            "UNWAVERING_ALTERATION",
            "ALLURING_ALTERATION",
            "PRISMATIC_ALTERATION",
            "WARRIOR_ALTERATION",
            "ROGUE_ALTERATION",
            "REAVER_ALTERATION",
            "PALADIN_ALTERATION");

    private ItemTypes() {}

    /** Whether a dr:type is something applied by dropping it on an item: orbs, affixes, enchant scrolls and protection scrolls. */
    public static boolean isModifier(String type) {
        if (type == null) return false;
        return type.endsWith("_ORB")
                || type.equals(AFFIX)
                || type.equals(SCROLL_WEAPON)
                || type.equals(SCROLL_ARMOR)
                || type.equals(PROTECTION_SCROLL);
    }

    /** The affix that converts a member of {@code family} ({@code vs defence find element}), null for none. */
    public static String familyAffix(String family) {
        return family == null ? null : FAMILY_AFFIX.get(family);
    }

    /** The class affix that turns another attribute into {@code stat} (strength, dexterity, intellect, vitality), null for none. */
    public static String classAffix(String stat) {
        return stat == null ? null : CLASS_AFFIX.get(stat);
    }

    /** "Fan Of Knives" → "FAN_OF_KNIVES": the id the shop catalog and the affix types derive from a bundled name. */
    public static String idOf(String name) {
        return name.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_|_$", "");
    }

    /** The id of a bundled affix name: "Warrior's Proficient Alteration" → {@code WARRIOR_ALTERATION}. */
    public static String affixIdOf(String bundledName) {
        return idOf(bundledName.replace("'s", "").replace("Proficient ", ""));
    }

    /**
     * The bundled name of an affix type ({@code WARRIOR_ALTERATION} → "Warrior's Proficient Alteration"); the id itself when
     * the bundled data does not list it.
     */
    public static String affixName(String affixType) {
        for (JsonObject o : WorldCatalog.section("affixes")) {
            if (!o.has("name")) continue;
            String n = o.get("name").getAsString();
            if (affixIdOf(n).equals(affixType)) return n;
        }
        return affixType;
    }
}
