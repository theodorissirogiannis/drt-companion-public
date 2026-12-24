package com.drtheory.companion.feature.shopping;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Lowest, median and highest of the prices seen (pure). {@code n} is the sample count; 0 samples give an empty result. */
public record ShopStats(int n, int min, int max, double median) {

    public static ShopStats of(List<Integer> prices) {
        if (prices == null || prices.isEmpty()) return new ShopStats(0, 0, 0, 0);
        List<Integer> s = new ArrayList<>(prices);
        Collections.sort(s);
        int n = s.size();
        double med = n % 2 == 1 ? s.get(n / 2) : (s.get(n / 2 - 1) + (double) s.get(n / 2)) / 2;
        return new ShopStats(n, s.get(0), s.get(n - 1), med);
    }

    /** The price rows of a stats block: {label, value} for Lowest, Median, Highest (gem amounts) and Seen; just Seen "no samples" when empty. */
    public List<String[]> rows() {
        if (n == 0) return Collections.singletonList(new String[] {"Seen", "no samples"});
        return List.of(
                new String[] {"Lowest", g(min)},
                new String[] {"Median", g(Math.round(median))},
                new String[] {"Highest", g(max)},
                new String[] {"Seen", n + (n == 1 ? " time" : " times")});
    }

    /** A gem amount in its short form: 950, 1.2k, 12.3k, 100k, 1.5m. */
    public static String shortGems(long v) {
        if (v < 1000) return String.valueOf(v);
        if (v < 1_000_000) return trim(v / 1000.0) + "k";
        return trim(v / 1_000_000.0) + "m";
    }

    private static String trim(double d) {
        String t = d >= 100 ? String.valueOf(Math.round(d)) : String.format(java.util.Locale.ROOT, "%.1f", d);
        return t.endsWith(".0") ? t.substring(0, t.length() - 2) : t;
    }

    private static String g(long v) {
        return String.format("%,d", v) + "g";
    }
}
