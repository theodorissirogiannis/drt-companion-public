package com.drtheory.companion.feature.death;

import java.util.regex.Pattern;

/**
 * The count behind death message line 80 ("Fuck you Akis and your RNG": 3 successful Chaos or +4, +5, +6 without a protection scroll).
 * DR prints no line for a success, so it is read from the item: the same item with its enchant level up (the +4, +5 and +6 steps count, the
 * first three do not) or with the Chaos flag newly set. A failure line ({@link #isFailure}) or an enchant that spent a protection scroll
 * starts the count again; the third success in a row ends it with a message, and the count starts over. Pure.
 */
public final class EnchantStreak {

    /** Successes in a row that make the message. */
    public static final int NEEDED = 3;
    /** The first enchant level whose step counts: +4. */
    public static final int FIRST_COUNTED_LEVEL = 4;
    /** {@code dr:item_flags} bit of an item an Orb of Chaos was used on. */
    public static final int CHAOS_FLAG = 16;

    /** What the streak reads of an item: its enchant level, its {@code dr:item_flags} and whether a protection scroll sits on it. */
    public record Stats(int level, int flags, boolean protectedItem) {}

    private static final Pattern FAILURE =
            Pattern.compile("^(?:Your enchantment scroll FAILED but .*|Item destroyed\\.)$");

    private int run;

    /** Whether a chat line (any spacing) says an enchant scroll failed: it saved a protected item, or the item was destroyed. */
    public static boolean isFailure(String line) {
        return line != null && FAILURE.matcher(line.strip()).matches();
    }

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
    public boolean observe(Stats before, Stats after) {
        int steps = 0;
        if (after.level() > before.level()) {
            if (before.protectedItem()) {
                run = 0;
                return false;
            }
            for (int lv = before.level() + 1; lv <= after.level(); lv++) if (lv >= FIRST_COUNTED_LEVEL) steps++;
        } else if (after.level() == before.level()
                && (after.flags() & CHAOS_FLAG) != 0
                && (before.flags() & CHAOS_FLAG) == 0) {
            steps = 1;
        }
        if (steps == 0) return false;
        run += steps;
        if (run < NEEDED) return false;
        run = 0;
        return true;
    }
}
