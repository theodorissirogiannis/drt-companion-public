package com.drtheory.companion.core.domain;

import java.util.Locale;

/**
 * The tier of each dungeon, by name (pure). DR's chat spells the names "Bandit Trove", "Conjurers Chapel" (no apostrophe), "Varenglade",
 * "Infernal Abyss" and "Towers of the Crystalline Void"; the region tab / mount lore adds "The" and the apostrophe ("The Conjurer's Chapel"),
 * so the name is compared without both. Tiers match the dungeon mounts: T1 Bandit Trove, T2 Conjurers Chapel, T3 Varenglade, T4 Infernal Abyss,
 * T5 Towers of the Crystalline Void.
 */
public final class DungeonTiers {

    /** The dungeon's tier 1-5, 0 for a name that is none of them (or null). */
    public static int of(String dungeon) {
        if (dungeon == null) return 0;
        String n = dungeon.toLowerCase(Locale.ROOT)
                .replace("'", "")
                .replace("’", "")
                .trim();
        if (n.contains("bandit trove")) return 1;
        if (n.contains("conjurers chapel")) return 2;
        if (n.contains("varenglade")) return 3;
        if (n.contains("infernal abyss")) return 4;
        if (n.contains("crystalline void") || n.contains("crystal void")) return 5;
        return 0;
    }

    private static final String[] CANONICAL = {
        null, "Bandit Trove", "Conjurers Chapel", "Varenglade", "Infernal Abyss", "Towers of the Crystalline Void"
    };

    /**
     * The one spelling of a dungeon's name ("Crystal Void" / "The Towers of the Crystalline Void" -> "Towers of the Crystalline Void"), the form
     * of the region tab; a name that is none of the five dungeons comes back unchanged (null stays null).
     */
    public static String canonical(String dungeon) {
        int t = of(dungeon);
        return t > 0 ? CANONICAL[t] : dungeon;
    }

    /**
     * The tier a kill counts under: the mob's own (its level, else its name colour) when the mod can read one, else the dungeon's tier while in a
     * dungeon, else 0. {@code levelTier} / {@code colourTier} are 0 when unknown.
     */
    public static int killTier(int levelTier, int colourTier, int dungeonTier) {
        if (levelTier > 0) return levelTier;
        if (colourTier > 0) return colourTier;
        return Math.max(0, dungeonTier);
    }

    private DungeonTiers() {}
}
