package com.drtheory.companion.feature.qol.death;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Whether a weapon "has a named or lored" look: DR prints an item's rarity and level on a line of its own ({@code "Legendary [Lv 15]"}),
 * and a named item (a boss's or an event's drop) carries a line of lore after it, and is Mythic. A common drop ends at that line. Pure.
 */
public final class WeaponFlair {

    private static final Pattern RARITY_LINE =
            Pattern.compile("^(Common|Uncommon|Rare|Epic|Legendary|Mythic|Red Mythic)\\s*\\[Lv \\d+]\\s*$");

    /** {@code loreClean}: the item's lore lines without colour codes. */
    public static boolean namedOrLored(List<String> loreClean) {
        for (int i = 0; i < loreClean.size(); i++) {
            String line = loreClean.get(i).trim();
            if (!RARITY_LINE.matcher(line).matches()) continue;
            if (line.startsWith("Mythic") || line.startsWith("Red Mythic")) return true;
            for (int j = i + 1; j < loreClean.size(); j++) if (!loreClean.get(j).isBlank()) return true;
            return false;
        }
        return false;
    }

    /** The affixes DR puts in front of a generated weapon's name (read from recorded logs, 659 distinct generated names). */
    private static final Set<String> PREFIXES = Set.of(
            "Dangerous",
            "Toxic",
            "Crippling",
            "Vampyric",
            "Crushing",
            "Precise",
            "Burning",
            "Penetrating",
            "Brutal",
            "Abyssal",
            "Sweeping",
            "Chilling",
            "Shocking",
            "Holy",
            "Chaotic",
            "Chaining",
            "Impaling",
            "Volleying",
            "Snaring",
            "Blinding",
            "Expert");

    /** The weapon types DR's generator names, tier 1 to 5 (melee and crossbows). */
    private static final Set<String> BASES = Set.of(
            "Shortsword",
            "Hatchet",
            "Club",
            "Sickle",
            "Broadsword",
            "Hammer",
            "Spiked Club",
            "Harvester",
            "Magic Sword",
            "Magic Axe",
            "Battle Hammer",
            "War Scythe",
            "Ancient Sword",
            "Ancient Axe",
            "Ancient Mace",
            "Ancient Scythe",
            "Greatsword",
            "Battle Axe",
            "Morning Star",
            "Reaper",
            "Light Crossbow",
            "Hunter's Crossbow",
            "Arbalest",
            "Steel Crossbow",
            "Ancient Crossbow",
            "Bow");

    private static final Pattern PLUS = Pattern.compile("^\\[\\+\\d+]\\s*");
    private static final Pattern OF = Pattern.compile("\\s+of\\s+(Slaughter|Phosphor)(\\s+(Slaughter|Phosphor))*$");

    /**
     * Whether the weapon's name in a kill line ("with [+6] Toxic Club of Slaughter") is not one DR generated: its words are not
     * "affixes, then a weapon type, then optionally 'of Slaughter' / 'of Phosphor'", so the owner of the weapon gave it a name of its
     * own (/rename, with no lore needed). An artifact ("Artifact: Zephyr Slash") and a missing weapon are not renamed. Mythic and
     * named-elite names are caught by their rarity line instead ({@link #namedOrLored}).
     */
    public static boolean renamed(String weapon) {
        if (weapon == null || weapon.isBlank() || weapon.startsWith("Artifact:")) return false;
        String n = OF.matcher(PLUS.matcher(weapon.trim()).replaceFirst("")).replaceFirst("");
        String[] words = n.trim().split("\\s+");
        int i = 0;
        while (i < words.length && PREFIXES.contains(words[i])) i++;
        String base = String.join(" ", java.util.Arrays.copyOfRange(words, i, words.length));
        return !BASES.contains(base);
    }

    private WeaponFlair() {}
}
