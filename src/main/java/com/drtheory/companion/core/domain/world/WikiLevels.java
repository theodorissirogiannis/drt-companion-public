package com.drtheory.companion.core.domain.world;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The level rule of the base stats (DMG, HP, ENERGY REGEN): DR raises them by 1% of the tier's median value for each level
 * above the median and lowers them the same below it, so a bracket is a straight line between the brackets at the tier's
 * first and last level. The max moves along that line; the min is the max times a ratio (the min/max of the first level's
 * bracket) that stays put up to the tier's knee level and then moves to the last level's ratio (tier 5 changes at level 100,
 * the other tiers over the whole tier). Rounded half up to the stat's decimals. Checked against every seen level of the
 * recorded game data; the Python mirror is {@code level_bracket} in scripts/itemdb/build_item_stats.py.
 * ARMOR does not grow with the level and is not worked out here.
 */
public final class WikiLevels {

    /** The [min, max] bracket at {@code level} from the brackets {@code f} (first level) and {@code l} (last level). */
    public static double[] bracket(
            double[] f, double[] l, int firstLevel, int lastLevel, int knee, int level, int decimals) {
        double mx = f[1] + (l[1] - f[1]) * (level - firstLevel) / (lastLevel - firstLevel);
        double mn;
        if (f[1] == 0 || l[1] == 0 || knee >= lastLevel) {
            mn = f[0] + (l[0] - f[0]) * (level - firstLevel) / (lastLevel - firstLevel);
        } else {
            double r0 = f[0] / f[1];
            double r1 = l[0] / l[1];
            mn = mx * (level <= knee ? r0 : r0 + (r1 - r0) * (level - knee) / (lastLevel - knee));
        }
        return new double[] {roundHalfUp(mn, decimals), roundHalfUp(mx, decimals)};
    }

    /** The level above which an attribute's min rises (tier 5). */
    public static final int ATTRIBUTE_KNEE = 100;

    /**
     * An attribute bracket {@code [min, max]} (the one of the levels up to 100) at {@code level}: above level 100 the min rises by
     * 5 % of (max - min) for each level (DR staff: "levels above 100 increase min rolls by 5 %"), rounded half up to the
     * bracket's decimals, and the max stays. The bracket itself at level 100 and below. Python mirror: {@code rise_at} in
     * scripts/itemdb/build_item_stats.py.
     */
    public static double[] attributeAt(double[] bracket, int level) {
        if (level <= ATTRIBUTE_KNEE) return bracket.clone();
        BigDecimal mn = BigDecimal.valueOf(bracket[0]);
        BigDecimal mx = BigDecimal.valueOf(bracket[1]);
        int scale = Math.max(
                0,
                Math.max(
                        mn.stripTrailingZeros().scale(), mx.stripTrailingZeros().scale()));
        BigDecimal rise = mx.subtract(mn)
                .multiply(new BigDecimal("0.05"))
                .multiply(BigDecimal.valueOf(level - ATTRIBUTE_KNEE))
                .setScale(scale, RoundingMode.HALF_UP);
        return new double[] {mn.add(rise).doubleValue(), bracket[1]};
    }

    /**
     * The brackets of a base stat at a level of its tier, one per part (a null entry where a bound is not known). A level seen
     * on an item is returned as it was seen; the first and last level are the stat's own brackets.
     */
    public static List<double[]> brackets(WikiRanges.Tier tier, WikiRanges.Stat stat, int level) {
        if (level == tier.firstLevel()) return stat.first();
        if (level == tier.lastLevel()) return stat.last();
        List<double[]> seen = stat.seenAs().get(level);
        if (seen != null) return seen;
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < stat.first().size(); i++) {
            double[] f = stat.first().get(i);
            double[] l = stat.last().get(i);
            out.add(
                    f == null || l == null
                            ? null
                            : bracket(f, l, tier.firstLevel(), tier.lastLevel(), tier.knee(), level, stat.decimals()));
        }
        return out;
    }

    /** True when an item of this level was seen showing this stat (the first and last level only with a seen basis). */
    public static boolean seen(WikiRanges.Tier tier, WikiRanges.Stat stat, int level) {
        if (level == tier.firstLevel()) return stat.firstBasis() == WikiRanges.Basis.OBSERVED;
        if (level == tier.lastLevel()) return stat.lastBasis() == WikiRanges.Basis.OBSERVED;
        return Arrays.stream(stat.seen()).anyMatch(x -> x == level);
    }

    private static double roundHalfUp(double v, int decimals) {
        double m = Math.pow(10, decimals);
        return Math.floor(v * m + 0.5) / m;
    }

    private WikiLevels() {}
}
