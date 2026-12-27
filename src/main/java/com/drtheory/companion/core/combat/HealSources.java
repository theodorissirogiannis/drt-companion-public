package com.drtheory.companion.core.combat;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Where a heal line's health came from: DR's {@code +N HP (<source>) [N Overhealth]} source word. Pure. */
public final class HealSources {

    public static final String REGEN = "regen",
            LIFESTEAL = "lifesteal",
            BLOOD_DRINKER = "blood_drinker",
            DEVOUR = "devour",
            BLOOD_RITES = "blood_rites",
            BLOOD_SIPHON = "blood_siphon",
            LEECHING_POISON = "leeching_poison",
            CLEANSING_AURA = "cleansing_aura",
            REJUVENATION = "rejuvenation",
            HOLY_MARCH = "holy_march",
            BEACON = "beacon",
            ALLY = "ally",
            POTION = "potion",
            OTHER = "other";

    /** The sources in the order the menu lists them. */
    public static final List<String> ALL = List.of(
            REGEN,
            LIFESTEAL,
            BLOOD_DRINKER,
            DEVOUR,
            BLOOD_RITES,
            BLOOD_SIPHON,
            LEECHING_POISON,
            CLEANSING_AURA,
            REJUVENATION,
            HOLY_MARCH,
            BEACON,
            ALLY,
            POTION,
            OTHER);

    /** Your own class skills and buffs, by the name DR prints in the heal line's bracket. */
    private static final java.util.Map<String, String> OWN = java.util.Map.of(
            "Blood Rites", BLOOD_RITES,
            "Blood Siphon", BLOOD_SIPHON,
            "Leeching Poison", LEECHING_POISON,
            "Cleansing Aura", CLEANSING_AURA,
            "Rejuvenation", REJUVENATION,
            "Holy March", HOLY_MARCH,
            "Beacon Buff", BEACON);

    private static final Pattern ALLY_OF = Pattern.compile("^.+'s .+$");

    private HealSources() {}

    /**
     * The source a heal line's bracket text stands for: "Healing" regeneration, "Life Steal", the Warrior passives "Blood Drinker"
     * (a share of your current HP, once a second on hit) and "Devour" (5 % of your maximum HP on a kill), your own class skills and the beacon buff by name ("Blood Rites", "Cleansing Aura", "Holy March", "Beacon Buff" …),
     * "Health Potion" / "Splash Potion" yours, "<P>'s ..." an ally's. */
    public static String of(String source) {
        String s = source.trim();
        if (s.equals("Healing")) return REGEN;
        if (s.equals("Life Steal")) return LIFESTEAL;
        if (s.equals("Blood Drinker")) return BLOOD_DRINKER;
        if (s.equals("Devour")) return DEVOUR;
        String own = OWN.get(s);
        if (own != null) return own;
        if (s.equals("Health Potion") || s.equals("Splash Potion")) return POTION;
        Matcher m = ALLY_OF.matcher(s);
        return m.matches() ? ALLY : OTHER;
    }

    /** The menu's name for a source. */
    public static String label(String source) {
        return switch (source) {
            case REGEN -> "Regeneration";
            case BLOOD_DRINKER -> "Blood Drinker";
            case DEVOUR -> "Devour";
            case BLOOD_RITES -> "Blood Rites";
            case BLOOD_SIPHON -> "Blood Siphon";
            case LEECHING_POISON -> "Leeching Poison";
            case CLEANSING_AURA -> "Cleansing Aura";
            case REJUVENATION -> "Rejuvenation";
            case HOLY_MARCH -> "Holy March";
            case BEACON -> "Beacon buff";
            case LIFESTEAL -> "Life steal";
            case ALLY -> "Ally abilities";
            case POTION -> "Potions";
            default -> "Other";
        };
    }
}
