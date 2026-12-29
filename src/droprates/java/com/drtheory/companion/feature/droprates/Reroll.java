package com.drtheory.companion.feature.droprates;

import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * Which button makes the page's items again. By level: +1 then -1 on the Item Level, so the level stays inside the starting tier.
 * By rarity: Rarity to the next value and back to RANDOM. The mouse buttons are assumed (left = +1 / next, right = -1 / previous)
 * and checked after each click: a click that moved the other way swaps them.
 */
final class Reroll {

    /** How the sampler makes a redraw. {@code AUTO} starts by level and changes to rarity when a level click does not redraw. */
    enum Method {
        AUTO,
        LEVEL,
        RARITY;

        static Method parse(@Nullable String s) {
            if (s != null) for (Method m : values()) if (m.name().equalsIgnoreCase(s.trim())) return m;
            return AUTO;
        }

        String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** A click on a slot with a mouse button (0 left, 1 right). */
    record Click(int slot, int button) {}

    private static final String FIRST_AFTER_RANDOM = "COMMON";

    private boolean levelSwapped;
    private boolean raritySwapped;
    private @Nullable Boolean lastUp;
    private boolean expectedUp;
    private int levelBefore;
    private int lastRarityButton;

    /** The next level click from {@code level} in tier {@code tier}: alternating, never leaving the tier. */
    Click levelClick(int level, int tier) {
        int lo = Page.tierLow(tier);
        int hi = Page.tierHigh(tier);
        boolean up = lastUp == null || !lastUp;
        if (level >= hi) up = false;
        if (level <= lo) up = true;
        lastUp = up;
        expectedUp = up;
        levelBefore = level;
        return new Click(Page.LEVEL_SLOT, up != levelSwapped ? 0 : 1);
    }

    /**
     * Checks the level a level click led to: when it moved the other way the buttons are swapped from now on. Returns a note, or
     * null when the click did what was expected (or did nothing).
     */
    @Nullable
    String levelLanded(int levelAfter) {
        int moved = levelAfter - levelBefore;
        if (moved == 0 || Math.abs(moved) != 1) return null;
        if ((moved > 0) == expectedUp) return null;
        levelSwapped = !levelSwapped;
        return "level buttons are swapped: left click is " + (levelSwapped ? "-1" : "+1");
    }

    /** The click that moves Rarity off RANDOM. */
    Click rarityOut() {
        lastRarityButton = raritySwapped ? 1 : 0;
        return new Click(Page.RARITY_SLOT, lastRarityButton);
    }

    /** The click that moves Rarity back to RANDOM: the other button of the one that left it. */
    Click rarityBack() {
        lastRarityButton = lastRarityButton == 0 ? 1 : 0;
        return new Click(Page.RARITY_SLOT, lastRarityButton);
    }

    /** Checks the rarity the out click led to (RANDOM goes to COMMON on "next"); a swap is noted. */
    @Nullable
    String rarityLanded(String rarityAfter) {
        if (rarityAfter.equals(Page.RANDOM) || rarityAfter.equals(FIRST_AFTER_RANDOM)) return null;
        raritySwapped = !raritySwapped;
        return "rarity buttons are swapped: left click is previous";
    }
}
