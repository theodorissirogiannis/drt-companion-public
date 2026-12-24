package com.drtheory.companion.feature.dungeon;

import com.drtheory.companion.feature.wiki.WikiDungeons;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One Dungeoneer modifier as the key builder knows it: what the item says ({@code loot}, {@code stack}) and what the wiki adds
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
public record DungeonMod(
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

    private static final List<String> RARITIES = List.of("common", "uncommon", "rare", "epic", "legendary");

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

    /** common = 0 up to legendary = 4; -1 when unknown. */
    public static int rarityRank(String rarity) {
        return RARITIES.indexOf(rarity.toLowerCase(Locale.ROOT));
    }

    /** Loot per difficulty point (an unrated modifier counts as difficulty 1). */
    public double lootPerDifficulty() {
        return loot / Math.max(1, difficultyRank(difficulty));
    }

    /** A modifier of the wiki, as the key builder knows it. */
    public static DungeonMod of(WikiDungeons.Modifier m) {
        return new DungeonMod(
                typeOf(m.name()), m.name(), m.loot(), m.damage(), m.stack(), m.rarity(), m.difficulty(), m.effect());
    }

    /** Every modifier of the wiki that a dungeon of {@code tier} offers (the common ones, and the tier 5 ones in tier 5). */
    public static List<DungeonMod> wikiFor(int tier) {
        WikiDungeons.Modifiers m = WikiDungeons.modifiers();
        List<DungeonMod> out = new ArrayList<>();
        for (WikiDungeons.Modifier w : m.common()) out.add(of(w));
        if (tier == 5) for (WikiDungeons.Modifier w : m.t5()) out.add(of(w));
        return out;
    }

    /** The wiki modifier that {@code name} (or {@code type}) means: the same name, else the same type, else a name a typo or two away. */
    public static DungeonMod match(List<DungeonMod> wiki, String name, String type) {
        String key = squash(name);
        for (DungeonMod w : wiki) if (squash(w.name()).equals(key)) return w;
        if (!type.isEmpty()) for (DungeonMod w : wiki) if (w.type().equals(type)) return w;
        DungeonMod best = null;
        int bestDistance = 3;
        for (DungeonMod w : wiki) {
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
    static int distance(String a, String b) {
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
    public static List<DungeonMod> sorted(List<DungeonMod> mods, Sort sort, boolean reversed) {
        Comparator<DungeonMod> by = switch (sort) {
            case DIFFICULTY -> Comparator.comparingInt(m -> difficultyRank(m.difficulty()));
            case LOOT -> Comparator.comparingDouble(DungeonMod::loot).reversed();
            case LOOT_PER_DIFFICULTY ->
                Comparator.comparingDouble(DungeonMod::lootPerDifficulty).reversed();
            case RARITY -> Comparator.comparingInt(m -> rarityRank(m.rarity()));
            case NAME -> Comparator.comparing(m -> m.name().toLowerCase(Locale.ROOT));
        };
        Comparator<DungeonMod> full = by.thenComparingInt((DungeonMod m) -> difficultyRank(m.difficulty()))
                .thenComparing(Comparator.comparingDouble(DungeonMod::loot).reversed())
                .thenComparingInt(m -> rarityRank(m.rarity()))
                .thenComparing(m -> m.name().toLowerCase(Locale.ROOT));
        List<DungeonMod> out = new ArrayList<>(mods);
        out.sort(reversed ? full.reversed() : full);
        return out;
    }

    /** The mods by type. */
    public static Map<String, DungeonMod> byType(List<DungeonMod> mods) {
        Map<String, DungeonMod> out = new java.util.LinkedHashMap<>();
        for (DungeonMod m : mods) out.put(m.type(), m);
        return out;
    }
}
