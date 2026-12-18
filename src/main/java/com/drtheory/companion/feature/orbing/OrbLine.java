package com.drtheory.companion.feature.orbing;

import java.util.ArrayList;
import java.util.List;

/**
 * One rolled stat of an item, as an orb rerolls it. A line has 1 roll, or 2 for a min-max stat (DMG, ARMOR: low end,
 * high end). Each roll is one targetable row with a stable key {@code "<stat>#<i>"}, e.g. {@code armor#0},
 * {@code armor#1}, {@code health_points#0}.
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
        OrbSpread[] spreads,
        double[] values) {

    /**
     * A targetable roll of a line.
     *
     * @param spread the values this roll can show
     * @param value  the shown value, NaN when unknown
     * @param now    the shown value's roll fraction 0..1 (the stored q when the lore has no value)
     */
    public record Row(
            String rowKey, String label, double q, boolean locked, OrbSpread spread, double value, double now) {}

    public OrbLine(String key, String label, double[] q, String valueText, String rangeText, boolean locked) {
        this(
                key,
                label,
                q,
                valueText,
                rangeText,
                locked,
                OrbSpread.parseRange(rangeText, q.length),
                OrbSpread.parseValues(valueText, q.length));
    }

    public int rolls() {
        return q.length;
    }

    public static String rowKey(String key, int i) {
        return key + "#" + i;
    }

    /** The label of roll i: the line's label, or "<LABEL> Low" / "<LABEL> High" on a two-roll line (D2). */
    public String rowLabel(int i) {
        return rolls() == 1 ? label : label + (i == 0 ? " Low" : " High");
    }

    public List<Row> rows() {
        List<Row> out = new ArrayList<>(rolls());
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
        return out;
    }
}
