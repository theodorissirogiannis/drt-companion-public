package com.drtheory.companion.core.text;

import java.util.Locale;

/**
 * Gem amounts as text (pure). Every number is formatted with {@link Locale#ROOT}, so a computer set to a comma-decimal
 * locale still shows "1.2k" and "1,950G" the way the server prints them.
 */
public final class Gems {

    private Gems() {}

    /** The amount with thousands separators: 1,950,000. */
    public static String grouped(long g) {
        return String.format(Locale.ROOT, "%,d", g);
    }

    /** The long form: "1,950G", "123k G", "3.20M G" (the odds box). */
    public static String longForm(long g) {
        if (g >= 1_000_000) return String.format(Locale.ROOT, "%.2fM G", g / 1e6);
        if (g >= 100_000) return String.format(Locale.ROOT, "%.0fk G", g / 1e3);
        return String.format(Locale.ROOT, "%,dG", g);
    }

    /** The short form: 950, 1.2k, 12.3k, 100k, 1.5m (the shop statistics). */
    public static String shortForm(long v) {
        if (v < 1000) return String.valueOf(v);
        if (v < 1_000_000) return trim(v / 1000.0) + "k";
        return trim(v / 1_000_000.0) + "m";
    }

    /** The compact form of a count: 950, 1.2k, 12k, 3.4m (the text scaler). */
    public static String compact(double v) {
        if (v >= 1_000_000) return trim1(v / 1_000_000) + "m";
        if (v >= 10_000) return Math.round(v / 1000) + "k";
        if (v >= 1_000) return trim1(v / 1000) + "k";
        return String.valueOf(Math.round(v));
    }

    private static String trim(double d) {
        String t = d >= 100 ? String.valueOf(Math.round(d)) : String.format(Locale.ROOT, "%.1f", d);
        return t.endsWith(".0") ? t.substring(0, t.length() - 2) : t;
    }

    private static String trim1(double v) {
        String s = String.format(Locale.ROOT, "%.1f", v);
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }
}
