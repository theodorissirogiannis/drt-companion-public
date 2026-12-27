package com.drtheory.companion.core.combat;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Holy Blessing (Paladin: "Healing you receive has a chance to be doubled") leaves no marker in DR's heal line. Sources whose heal is
 * a fixed size (Rejuvenation, Holy March, Devour, potions, the beacon buff) show it as an exact double, so a heal of about twice the
 * usual amount of its source counts as doubled. Sources that vary (life steal, regeneration, Blood Rites ...) are left out. Pure.
 */
public final class HealDoubles {

    /** The sources whose heals have a fixed size. */
    static final Set<String> ELIGIBLE = Set.of(
            HealSources.REJUVENATION,
            HealSources.HOLY_MARCH,
            HealSources.DEVOUR,
            HealSources.POTION,
            HealSources.BEACON);

    /** Heals of a source it needs before it judges: the baseline. */
    static final int MIN_BASELINE = 3;

    /** The newest heals a baseline is the median of. */
    static final int WINDOW = 20;

    /** How far from twice the baseline a heal may be: this share of it, and at least {@link #MIN_SLACK} HP. */
    static final double TOLERANCE = 0.015;

    static final long MIN_SLACK = 2;

    private final Map<String, ArrayDeque<Long>> recent = new HashMap<>();

    /** Whether {@code source} is one whose doubled heals can be told. */
    public static boolean eligible(String source) {
        return ELIGIBLE.contains(source);
    }

    /**
     * A heal of {@code amount} from {@code source} ({@link HealSources}) was read. True when it is a doubled heal (its extra is half of
     * it); a doubled heal does not move the baseline, any other heal does.
     */
    public boolean observe(String source, long amount) {
        if (!eligible(source) || amount <= 0) return false;
        ArrayDeque<Long> q = recent.computeIfAbsent(source, k -> new ArrayDeque<>());
        if (q.size() >= MIN_BASELINE) {
            long twice = 2 * median(q);
            if (Math.abs(amount - twice) <= Math.max(MIN_SLACK, Math.round(twice * TOLERANCE))) return true;
        }
        q.addLast(amount);
        if (q.size() > WINDOW) q.removeFirst();
        return false;
    }

    /** Forgets every baseline (disconnect). */
    public void reset() {
        recent.clear();
    }

    private static long median(ArrayDeque<Long> q) {
        long[] a = q.stream().mapToLong(Long::longValue).toArray();
        Arrays.sort(a);
        return a[a.length / 2];
    }
}
