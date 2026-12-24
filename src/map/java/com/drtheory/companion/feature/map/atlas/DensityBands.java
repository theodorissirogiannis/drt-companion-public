package com.drtheory.companion.feature.map.atlas;

import com.drtheory.companion.core.domain.Tier;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Mob density bands from mob levels. A tier spans 20 levels (T1 1-20, T2 21-40, T3 41-60, T4 61-80, T5 81-100); within
 * a tier levels 1-5 are Very Low, 6-10 Low, 11-15 Mid, 16-20 High. T5: 81-85 Very Low, 86-90 Low, 91-95 Mid, 96-99 High, 100-105 Highest
 * (T5 only). A sub-region's densities are the distinct (tier, band) pairs of the levels sampled in it, written as the wiki's
 * {@code tiers} string ("1:Very Low,2:Mid"). The same rule is in scripts/map/gen_subregions.py (the bundled densities). Pure.
 */
public final class DensityBands {

    public static final List<String> BANDS = List.of("Very Low", "Low", "Mid", "High", "Highest");
    /** The most mob levels there are. */
    public static final int MAX_LEVEL = 105;

    /** {tier, band index} of a mob level, or null when it is outside 1..105. */
    public static int[] of(int level) {
        if (level < 1 || level > MAX_LEVEL) return null;
        if (level >= 100) return new int[] {5, 4};
        return new int[] {Tier.fromLevel(level).number(), ((level - 1) % 20) / 5};
    }

    /** The {@code tiers} string of sampled levels ({@code level -> readings}): distinct pairs, by tier then band; "" for none. */
    public static String tiers(Map<Integer, Integer> levels) {
        return tiers(levels.keySet());
    }

    public static String tiers(Collection<Integer> levels) {
        TreeSet<Integer> keys = new TreeSet<>();
        for (int level : levels) {
            int[] b = of(level);
            if (b != null) keys.add(b[0] * 10 + b[1]);
        }
        StringBuilder sb = new StringBuilder();
        for (int k : keys) {
            if (sb.length() > 0) sb.append(',');
            sb.append(k / 10).append(':').append(BANDS.get(k % 10));
        }
        return sb.toString();
    }

    /** How many readings of a level map count (levels outside 1..105 do not). */
    public static int readings(Map<Integer, Integer> levels) {
        int n = 0;
        for (Map.Entry<Integer, Integer> e : levels.entrySet()) if (of(e.getKey()) != null) n += e.getValue();
        return n;
    }

    private DensityBands() {}
}
