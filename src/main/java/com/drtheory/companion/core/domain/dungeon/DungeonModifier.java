package com.drtheory.companion.core.domain.dungeon;

import com.drtheory.companion.core.domain.Rarity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One Dungeoneer modifier as the key builder knows it (the dungeon module builds it from the wiki): what the item says ({@code loot}, {@code stack}) and what the wiki adds
 * ({@code damage}, {@code difficulty}, {@code effect}).
 *
 * @param type the modifier type, the name in upper snake case ({@code MONSTER_RARITY}): the key under which a key stores it
 * @param name the display name ("Monster Rarity")
 * @param loot the loot multiplier one stack adds (0.15 for +0.15x)
 * @param damage the percent every monster's damage rises by one stack
 * @param stack the most stacks a key may hold
 * @param rarity Common, Uncommon, Rare, Epic or Legendary
 * @param difficulty the wiki's rating: low, medium, hard (or high / very_high); empty when the wiki has no such modifier
 * @param effect the wiki's effect text (empty when unknown)
 */
public record DungeonModifier(
        String type, String name, double loot, int damage, int stack, String rarity, String difficulty, String effect) {

    /** How the table can be ordered. */
    public enum Sort {
        DIFFICULTY,
        LOOT,
        LOOT_PER_DIFFICULTY,
        RARITY,
        NAME;

        /** The next order, wrapping. */
        public Sort next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    /** The modifier type of a display name: {@code "Monster Rarity"} gives {@code MONSTER_RARITY}. */
    public static String typeOf(String name) {
        String t = name.replaceAll("(?i)^dungeon modifier:\\s*", "")
                .trim()
                .replaceAll("[^A-Za-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        return t.toUpperCase(Locale.ROOT);
    }

    /** low = 1, medium = 2, hard / high = 3, very high = 4; 0 when unknown. */
    public static int difficultyRank(String difficulty) {
        return switch (difficulty.toLowerCase(Locale.ROOT).replace('_', ' ').trim()) {
            case "low", "easy" -> 1;
            case "medium" -> 2;
            case "hard", "high" -> 3;
            case "very high", "very hard" -> 4;
            default -> 0;
        };
    }

    /** {@link Rarity#rank} of a gear rarity named in any case (common = 1 up to legendary = 5); 0 when unknown (a mythic is none). */
    public static int rarityRank(String rarity) {
        Rarity r = Rarity.parse(rarity.toUpperCase(Locale.ROOT));
        return r == null || !Rarity.GEAR.contains(r) ? 0 : r.rank();
    }

    /** Loot per difficulty point (an unrated modifier counts as difficulty 1). */
    public double lootPerDifficulty() {
        return loot / Math.max(1, difficultyRank(difficulty));
    }

    /** The wiki modifier that {@code name} (or {@code type}) means: the same name, else the same type, else a name a typo or two away. */
    public static DungeonModifier match(List<DungeonModifier> wiki, String name, String type) {
        String key = squash(name);
        for (DungeonModifier w : wiki) if (squash(w.name()).equals(key)) return w;
        if (!type.isEmpty()) for (DungeonModifier w : wiki) if (w.type().equals(type)) return w;
        DungeonModifier best = null;
        int bestDistance = 3;
        for (DungeonModifier w : wiki) {
            int d = distance(squash(w.name()), key);
            if (d < bestDistance) {
                best = w;
                bestDistance = d;
            }
        }
        return best;
    }

    private static String squash(String name) {
        return typeOf(name).replace("_", "").toLowerCase(Locale.ROOT);
    }

    /** The edit distance of two short strings. */
    public static int distance(String a, String b) {
        int[] prev = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int[] cur = new int[b.length() + 1];
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++)
                cur[j] = Math.min(
                        Math.min(cur[j - 1], prev[j]) + 1, prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            prev = cur;
        }
        return prev[b.length()];
    }

    /**
     * The mods ordered by {@code sort}: difficulty, loot and loot per difficulty put the best first, easiest first for difficulty;
     * rarity and name ascending. Ties fall back to difficulty, loot, rarity, then name, so the order is stable.
     */
    public static List<DungeonModifier> sorted(List<DungeonModifier> mods, Sort sort, boolean reversed) {
        Comparator<DungeonModifier> by = switch (sort) {
            case DIFFICULTY -> Comparator.comparingInt(m -> difficultyRank(m.difficulty()));
            case LOOT -> Comparator.comparingDouble(DungeonModifier::loot).reversed();
            case LOOT_PER_DIFFICULTY ->
                Comparator.comparingDouble(DungeonModifier::lootPerDifficulty).reversed();
            case RARITY -> Comparator.comparingInt(m -> rarityRank(m.rarity()));
            case NAME -> Comparator.comparing(m -> m.name().toLowerCase(Locale.ROOT));
        };
        Comparator<DungeonModifier> full = by.thenComparingInt((DungeonModifier m) -> difficultyRank(m.difficulty()))
                .thenComparing(Comparator.comparingDouble(DungeonModifier::loot).reversed())
                .thenComparingInt(m -> rarityRank(m.rarity()))
                .thenComparing(m -> m.name().toLowerCase(Locale.ROOT));
        List<DungeonModifier> out = new ArrayList<>(mods);
        out.sort(reversed ? full.reversed() : full);
        return out;
    }

    /** The mods by type. */
    public static Map<String, DungeonModifier> byType(List<DungeonModifier> mods) {
        Map<String, DungeonModifier> out = new java.util.LinkedHashMap<>();
        for (DungeonModifier m : mods) out.put(m.type(), m);
        return out;
    }
}
