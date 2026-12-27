package com.drtheory.companion.core.domain.upgrade;

import java.util.List;

/**
 * The standard odds the Orbing tab shows for the plus scrolls and the Orb of Chaos, set by the owner from the recorded tries
 * (2026-12-26). Pure.
 */
public final class StandardOdds {

    private StandardOdds() {}

    /** The percent chance an Orb of Chaos destroys the item. */
    public static final int CHAOS_DESTROYED = 33;

    /** The item level from which an Orb of Chaos can no longer give +5 levels. */
    public static final int LEVEL_CAP = 100;

    /**
     * Whether an Orb of Chaos can give {@code c} to an item of group {@code g} that survives it (owner, 2026-12-26, from the
     * recorded uses): a normal item gets +3 enchants, one more line, 100% everything or +5 levels; a mythic one gets +3 enchants,
     * transcend, or +5 levels with 100% everything as one result ({@link ChaosImprovement#PLUS_FIVE_LEVELS}); a red mythic one
     * the same with an augment on every line instead of transcend. From {@link #LEVEL_CAP} on, +5 levels is gone and a
     * mythic or red mythic item's third result is 100% everything alone.
     */
    public static boolean chaosPossible(UpgradeStats.Group g, boolean atCap, ChaosImprovement c) {
        return switch (c) {
            case PLUS_THREE_ENCHANTS -> true;
            case ONE_MORE_LINE -> g == UpgradeStats.Group.NORMAL;
            case TRANSCEND -> g == UpgradeStats.Group.MYTHIC;
            case AUGMENT_ALL -> g == UpgradeStats.Group.RED_MYTHIC;
            case PLUS_FIVE_LEVELS -> !atCap;
            case ALL_MAX -> g == UpgradeStats.Group.NORMAL || atCap;
            case OTHER -> false;
        };
    }

    private static final List<ChaosImprovement> DISPLAY_ORDER = List.of(
            ChaosImprovement.PLUS_THREE_ENCHANTS,
            ChaosImprovement.ONE_MORE_LINE,
            ChaosImprovement.ALL_MAX,
            ChaosImprovement.PLUS_FIVE_LEVELS,
            ChaosImprovement.TRANSCEND,
            ChaosImprovement.AUGMENT_ALL);

    /**
     * The results an Orb of Chaos gives a group of items (at any item level), in the order the pages show them. {@link
     * ChaosImprovement#OTHER}, the classifier's fallback, is never listed.
     */
    public static List<ChaosImprovement> possible(UpgradeStats.Group g) {
        return DISPLAY_ORDER.stream()
                .filter(c -> chaosPossible(g, false, c) || chaosPossible(g, true, c))
                .toList();
    }

    /** The percent share of {@code c} among the results of a surviving item: every possible result is equally likely; 0 when impossible. */
    public static double chaosShare(UpgradeStats.Group g, boolean atCap, ChaosImprovement c) {
        if (!chaosPossible(g, atCap, c)) return 0;
        int n = 0;
        for (ChaosImprovement o : ChaosImprovement.values()) if (chaosPossible(g, atCap, o)) n++;
        return 100.0 / n;
    }

    /**
     * The percent chance one Orb of Chaos on a normal item adds one more line, and that line is the one wanted: it survives, the
     * result is "one more line" and the new line is the wanted one; {@code lineChance} is the percent chance the new line is it.
     */
    public static double chaosWantedLine(boolean atCap, double lineChance) {
        return (100 - CHAOS_DESTROYED)
                / 100.0
                * chaosShare(UpgradeStats.Group.NORMAL, atCap, ChaosImprovement.ONE_MORE_LINE)
                / 100.0
                * lineChance;
    }

    /** The chance (percent) of success of the plus scrolls in a row from +{@code from} to +{@code to}, with no protection. */
    public static double plusChain(int from, int to) {
        return plusChain(from, to, 0);
    }

    /** The same chain with {@code bonus} percentage points added to every scroll's rate (a success buff such as {@link EnchantRules#AVALON_BONUS}). */
    public static double plusChain(int from, int to, int bonus) {
        double p = 1;
        for (int t = from + 1; t <= to; t++) p *= Math.min(100, EnchantRules.plusSuccess(t) + bonus) / 100.0;
        return p * 100;
    }
}
