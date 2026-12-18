package com.drtheory.companion.core.combat;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Where a heal line's health came from: DR's {@code +N HP (<source>) [N Overhealth]} source word. Pure. */
public final class HealSources {

    public static final String REGEN = "regen",
            LIFESTEAL = "lifesteal",
            ALLY = "ally",
            POTION = "potion",
            OTHER = "other";

    /** The sources in the order the menu lists them. */
    public static final List<String> ALL = List.of(REGEN, LIFESTEAL, ALLY, POTION, OTHER);

    private static final Pattern ALLY_OF = Pattern.compile("^.+'s .+$");

    private HealSources() {}

    /** The source a heal line's bracket text stands for: "Healing" regeneration, "Life Steal", "Health Potion" / "Splash Potion" yours, "<P>'s ..." an ally's. */
    public static String of(String source) {
        String s = source.trim();
        if (s.equals("Healing")) return REGEN;
        if (s.equals("Life Steal")) return LIFESTEAL;
        if (s.equals("Health Potion") || s.equals("Splash Potion")) return POTION;
        Matcher m = ALLY_OF.matcher(s);
        return m.matches() ? ALLY : OTHER;
    }

    /** The menu's name for a source. */
    public static String label(String source) {
        return switch (source) {
            case REGEN -> "Regeneration";
            case LIFESTEAL -> "Life steal";
            case ALLY -> "Ally abilities";
            case POTION -> "Potions";
            default -> "Other (beacon ...)";
        };
    }
}
