package com.drtheory.companion.core.domain.upgrade;

/**
 * Dungeon Realms' enchant rules in one place: the scroll and Orb of Chaos caps, the protection limit and the success rate of
 * each plus scroll. Pure.
 */
public final class EnchantRules {

    private EnchantRules() {}

    /** The highest enchant an enchant scroll reaches. */
    public static final int MAX_ENCHANT = 8;

    /** The highest enchant an Orb of Chaos reaches (+3, at most this). */
    public static final int MAX_CHAOS_ENCHANT = 9;

    /** The enchant levels an Orb of Chaos adds ("+3 enchants"). */
    public static final int CHAOS_STEP = 3;

    /**
     * The highest plus level (the level a scroll aims at, the "+N" of the tables) a protection scroll can be used on: DR does not
     * protect items above it (owner-stated; the owner's records hold no saved attempt aimed at +7 or +8).
     */
    public static final int MAX_PROTECTED_LEVEL = 6;

    /** The lowest and highest level a plus scroll aims at that has a standard rate. */
    public static final int FIRST_PLUS = 4, LAST_PLUS = 8;

    /** The success points the Lost City of Avalon stronghold buff adds to every plus scroll. */
    public static final int AVALON_BONUS = 5;

    private static final int[] PLUS_SUCCESS = {75, 60, 50, 45, 40};

    /** Whether a protection scroll can be on an item when a scroll aims at {@code target}. */
    public static boolean canProtect(int target) {
        return target <= MAX_PROTECTED_LEVEL;
    }

    /** The percent chance a plus scroll aiming at {@code target} succeeds; -1 outside +4 to +8. */
    public static int plusSuccess(int target) {
        return target < FIRST_PLUS || target > LAST_PLUS ? -1 : PLUS_SUCCESS[target - FIRST_PLUS];
    }
}
