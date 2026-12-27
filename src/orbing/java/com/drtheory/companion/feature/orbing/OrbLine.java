package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.item.RangeSpread;
import java.util.ArrayList;
import java.util.List;

/**
 * One rolled stat of an item, as an orb rerolls it. A line has 1 roll, or 2 for a min-max stat (DMG, ARMOR: low end,
 * high end). Each roll is one targetable row with a stable key {@code "<stat>#<i>"}, e.g. {@code armor#0},
 * {@code armor#1}, {@code health_points#0}. A two-roll line has a third row, {@code "<stat>#avg"} ("DMG Avg"): the mean
 * of its two roll fractions, so one target can cover both ends ({@link OrbOdds} counts its pairs exactly).
 *
 * @param key       stat key without the {@code dr:} prefix ({@code health_points}, {@code critical_hit})
 * @param label     lore label ({@code HP}, {@code CRITICAL HIT}, {@code DMG})
 * @param q         the stored roll fractions 0..1, one per roll; only used to see that the item changed and as a fallback
 *                  when the lore has no value
 * @param valueText lore value as printed ({@code +5333}, {@code +18 - 19}, {@code +8%}), or "" when the lore has none
 * @param rangeText lore range as printed ({@code 5302-5509}, {@code 17-18, 19-20}), or ""
 * @param locked    imprinted by the Enchanter: shown, never targeted
 * @param spreads   the possible values of each roll, from the lore range (D5)
 * @param values    the shown value of each roll (NaN when the lore has none)
 */
public record OrbLine(
        String key,
        String label,
        double[] q,
        String valueText,
        String rangeText,
        boolean locked,
        RangeSpread[] spreads,
        double[] values) {

    /**
     * A targetable roll of a line.
     *
     * @param spread the values this roll can show
     * @param value  the shown value, NaN when unknown
     * @param now    the shown value's roll fraction 0..1 (the stored q when the lore has no value)
     */
    public record Row(
            String rowKey, String label, double q, boolean locked, RangeSpread spread, double value, double now) {}

    public OrbLine(String key, String label, double[] q, String valueText, String rangeText, boolean locked) {
        this(
                key,
                label,
                q,
                valueText,
                rangeText,
                locked,
                RangeSpread.parseRange(rangeText, q.length),
                RangeSpread.parseValues(valueText, q.length));
    }

    public int rolls() {
        return q.length;
    }

    public static String rowKey(String key, int i) {
        return key + "#" + i;
    }

    /** Suffix of the average row of a two-roll line. */
    public static final String AVG = "avg";

    /** The key of the average row of line {@code key}. */
    public static String avgKey(String key) {
        return key + "#" + AVG;
    }

    /** Whether {@code rowKey} is the average row of a two-roll line. */
    public static boolean isAvg(String rowKey) {
        return rowKey.endsWith("#" + AVG);
    }

    /** The keys of the two rolls an average row stands for ({@code dmg#avg} gives {@code dmg#0}, {@code dmg#1}). */
    public static String[] parts(String avgRowKey) {
        String base = avgRowKey.substring(0, avgRowKey.length() - AVG.length() - 1);
        return new String[] {rowKey(base, 0), rowKey(base, 1)};
    }

    /**
     * The values the mean of two rolls can show, for display only: from the mean of the lows to the mean of the highs,
     * one digit finer than the rolls (the mean of 467 and 485 is 476, of 466 and 485 is 475.5).
     */
    static RangeSpread meanSpread(RangeSpread a, RangeSpread b) {
        return new RangeSpread((a.lo() + b.lo()) / 2, (a.hi() + b.hi()) / 2, Math.max(a.decimals(), b.decimals()) + 1);
    }

    /** The label of roll i: the line's label, or "<LABEL> Low" / "<LABEL> High" on a two-roll line (D2). */
    public String rowLabel(int i) {
        return rolls() == 1 ? label : label + (i == 0 ? " Low" : " High");
    }

    /** The rows of every roll, then on a two-roll line its average row ({@code "<LABEL> Avg"}). */
    public List<Row> rows() {
        List<Row> out = new ArrayList<>(rolls() + 1);
        for (int i = 0; i < rolls(); i++) {
            double v = values[i];
            out.add(new Row(
                    rowKey(key, i),
                    rowLabel(i),
                    q[i],
                    locked,
                    spreads[i],
                    v,
                    Double.isNaN(v) ? q[i] : spreads[i].rollOf(v)));
        }
        if (rolls() == 2) {
            Row lo = out.get(0), hi = out.get(1);
            out.add(new Row(
                    avgKey(key),
                    label + " Avg",
                    (lo.q() + hi.q()) / 2,
                    locked,
                    meanSpread(lo.spread(), hi.spread()),
                    (lo.value() + hi.value()) / 2,
                    (lo.now() + hi.now()) / 2));
        }
        return out;
    }
}
