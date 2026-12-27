package com.drtheory.companion.core.domain.item;

import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The finite set of values one rolled line can show, from the range printed in the lore (D5): {@code lo..hi} at the
 * precision it is printed in, e.g. 10-12 is {10, 11, 12} (3 values), 11.04-11.25 is 22 values at 0.01, 5302-5509 is 208.
 * Every value is equally likely. A value's roll % is {@code (v - lo) / (hi - lo)}, 100 % when {@code lo == hi}. Index
 * {@code i} is the i-th value from {@code lo}. Pure, no Minecraft types.
 *
 * @param decimals digits after the point the range is printed with
 */
public record RangeSpread(double lo, double hi, int decimals) {

    private static final Pattern PARENS = Pattern.compile("\\([^)]*\\)");

    /** Used when the lore has no range: 0..100 in whole percent (101 values), the roll % itself. */
    public static final RangeSpread PERCENT = new RangeSpread(0, 100, 0);

    private static final double EPS = 1e-9;
    private static final Pattern PART =
            Pattern.compile("^\\s*(\\d[\\d,]*(?:\\.\\d+)?)\\s*(?:-\\s*(\\d[\\d,]*(?:\\.\\d+)?))?\\s*$");

    private double scale() {
        return Math.pow(10, decimals);
    }

    /** How many values the range holds (at least 1). */
    public int count() {
        return (int) Math.max(1, Math.min(10_000_000L, Math.round((hi - lo) * scale()) + 1));
    }

    /** The value at index i. */
    public double value(int i) {
        return lo + i / scale();
    }

    /** Roll fraction (0..1) of the value at index i. */
    public double roll(int i) {
        int n = count();
        return n <= 1 ? 1 : i / (double) (n - 1);
    }

    /** Roll fraction (0..1) of a shown value, clamped; 1 when {@code lo == hi}. */
    public double rollOf(double v) {
        if (hi <= lo) return 1;
        return Math.max(0, Math.min(1, (v - lo) / (hi - lo)));
    }

    /** The first index whose roll fraction is at least {@code frac} (0..1); clamped to the last index. */
    public int firstAtLeast(double frac) {
        int n = count();
        if (n <= 1 || frac <= 0) return 0;
        return (int) Math.max(0, Math.min(n - 1, Math.ceil(frac * (n - 1) - EPS)));
    }

    /** A value as the lore prints it at this precision: "11", "11.04". */
    public String format(double v) {
        return decimals == 0 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%." + decimals + "f", v);
    }

    /** A printed number without its thousands commas. */
    private static double num(String s) {
        return Double.parseDouble(s.replace(",", ""));
    }

    private static int decimalsOf(String s) {
        int p = s.indexOf('.');
        return p < 0 ? 0 : s.length() - p - 1;
    }

    /** One range part, "10-12", "5" or "11.04-11.25"; null when it is not one or {@code hi < lo}. */
    public static RangeSpread parse(String part) {
        if (part == null) return null;
        Matcher m = PART.matcher(part);
        if (!m.matches()) return null;
        String a = m.group(1), b = m.group(2) == null ? a : m.group(2);
        double lo = num(a), hi = num(b);
        if (hi < lo) return null;
        return new RangeSpread(lo, hi, Math.max(decimalsOf(a.replace(",", "")), decimalsOf(b.replace(",", ""))));
    }

    /**
     * The spreads of a lore range for a line with {@code rolls} rolls: one part for a one-roll line ("10-12"), two for
     * a min-max line ("17-18, 19-20"). A part that is missing or unreadable gives {@link #PERCENT}.
     */
    public static RangeSpread[] parseRange(String range, int rolls) {
        RangeSpread[] out = new RangeSpread[rolls];
        String[] parts = range == null ? new String[0] : StatLine.parts(range);
        for (int i = 0; i < rolls; i++) {
            RangeSpread s = rolls == 1 || parts.length == rolls ? parse(i < parts.length ? parts[i] : null) : null;
            out[i] = s == null ? PERCENT : s;
        }
        return out;
    }

    private static final Pattern NUMBER = Pattern.compile("\\d[\\d,]*(?:\\.\\d+)?");

    /**
     * The shown values of a lore value text for a line with {@code rolls} rolls, e.g. "+5333", "+18 - 19", "+11.07/s".
     * Suffixes (an enchant / augment bonus like " +2%" or "(+5)") are dropped: only the first {@code rolls} numbers
     * count. A value that is missing gives NaN.
     */
    public static double[] parseValues(String value, int rolls) {
        double[] out = new double[rolls];
        Arrays.fill(out, Double.NaN);
        if (value == null) return out;
        Matcher m = NUMBER.matcher(PARENS.matcher(value).replaceAll(""));
        for (int i = 0; i < rolls && m.find(); i++) out[i] = num(m.group());
        return out;
    }
}
