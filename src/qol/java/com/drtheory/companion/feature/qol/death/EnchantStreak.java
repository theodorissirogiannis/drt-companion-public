package com.drtheory.companion.feature.qol.death;

import com.drtheory.companion.api.v0.fact.EnchantStats;
import com.drtheory.companion.core.domain.Chaos;
import com.drtheory.companion.core.domain.event.EnchantFailed;
import com.drtheory.companion.core.domain.upgrade.UpgradeAttempt;
import com.drtheory.companion.core.domain.upgrade.UpgradeClassifier;

/**
 * The count behind death message line 80 ("Fuck you Akis and your RNG": 3 successful Chaos or +4, +5, +6 without a protection scroll).
 * DR prints no line for a success, so it is read from the item: the same item with its enchant level up (the +4, +5 and +6 steps count, the
 * first three do not) or with the Chaos flag newly set. A failure line ({@link EnchantFailed}) or an enchant that spent a protection scroll
 * starts the count again; the third success in a row ends it with a message, and the count starts over. Pure.
 */
public final class EnchantStreak {

    /** Successes in a row that make the message. */
    public static final int NEEDED = 3;
    /** The first enchant level whose step counts: +4. */
    public static final int FIRST_COUNTED_LEVEL = UpgradeAttempt.FIRST_COUNTED;
    /** {@code dr:item_flags} bit of an item an Orb of Chaos was used on. */
    public static final int CHAOS_FLAG = Chaos.FLAG;

    private int run;

    /** The successes counted so far. */
    public int run() {
        return run;
    }

    /** An enchant failed: the count starts over. */
    public void failed() {
        run = 0;
    }

    /** The count starts over (a new character, a disconnect). */
    public void reset() {
        run = 0;
    }

    /**
     * One item changed from {@code before} to {@code after}. Returns true when this was the success that makes the message (the count is
     * then back to 0). A protected item's enchant ends the count; levels below +4 and every other change leave it alone.
     */
    public boolean observe(EnchantStats before, EnchantStats after) {
        int steps = 0;
        if (UpgradeClassifier.chaosGained(before.flags(), after.flags())) {
            steps = 1; // a chaos result that raises the level ("+3 enchants") is one chaos step, never plus successes
        } else if (after.level() > before.level()) {
            if (before.protectedItem()) {
                run = 0;
                return false;
            }
            steps = UpgradeClassifier.countedSteps(before.level(), after.level());
        }
        if (steps == 0) return false;
        run += steps;
        if (run < NEEDED) return false;
        run = 0;
        return true;
    }
}
