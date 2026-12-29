package com.drtheory.companion.core.stats;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** The text of a Statistics row: its name, the base rate, your count and your luck. Pure. */
public final class StatsText {

    private static final Map<String, String> TABLES = Map.ofEntries(
            Map.entry("T1", "Gear"),
            Map.entry("T2", "Artifact"),
            Map.entry("T3", "Slime"),
            Map.entry("T4", "Realmbinder"),
            Map.entry("T5", "Named elite"),
            Map.entry("T6", "Key"),
            Map.entry("T7", "Gem"),
            Map.entry("T8", "Parchment"),
            Map.entry("T9", "Tablet"),
            Map.entry("T10", "Titan"),
            Map.entry("T11", "Dungeon"),
            Map.entry("T12", "Mining"),
            Map.entry("T13", "Fishing"),
            Map.entry("T14", "Chest"),
            Map.entry("T15", "Altar"));

    private StatsText() {}

    /** The row's name from its table and fields, e.g. {@code Gear · T3 · elite}. */
    public static String label(String table, Map<String, String> fields) {
        StringBuilder sb = new StringBuilder(TABLES.getOrDefault(table, table));
        // the tier first, then the other fields by name
        Map<String, String> ordered = new TreeMap<>(
                (a, b) -> "tier".equals(a) ? ("tier".equals(b) ? 0 : -1) : "tier".equals(b) ? 1 : a.compareTo(b));
        ordered.putAll(fields);
        for (Map.Entry<String, String> e : ordered.entrySet()) {
            String v = e.getValue();
            String part = switch (e.getKey()) {
                case "tier" -> "T" + v;
                case "elite" -> "true".equals(v) ? "elite" : "false".equals(v) ? "" : v;
                case "itemFind" -> "true".equals(v) ? "with Item Find" : "";
                default -> v.replace('_', ' ');
            };
            if (!part.isEmpty()) sb.append(" · ").append(part);
        }
        return sb.toString();
    }

    /** {@code hits} of {@code trials} as "1 in N" (or a percentage from 10%); "-" without trials, "none" without hits. */
    public static String rate(long hits, long trials) {
        if (trials <= 0) return "-";
        if (hits <= 0) return "none";
        double denominator = (double) trials / hits;
        if (denominator < 1) return "1 in " + String.format(Locale.ROOT, "%.2g", denominator);
        return "1 in " + number(Math.round(denominator));
    }

    /** The base column: the rate of the recorded play. */
    public static String base(StatsView.Row r) {
        return rate(r.baseHits(), r.baseTrials());
    }

    /** The own column: {@code hits/trials} and the rate; "-" before the first trial. */
    public static String own(StatsView.Row r) {
        if (r.ownTrials() <= 0) return "-";
        String counts = number(r.ownHits()) + "/" + number(r.ownTrials());
        return r.ownHits() > 0 ? counts + " (" + rate(r.ownHits(), r.ownTrials()) + ")" : counts;
    }

    /** The luck column, e.g. {@code 1.4x}; empty when the row has no luck. */
    public static String luck(StatsView.Row r) {
        return r.hasLuck() ? deviation(r.luckRatio()) : "";
    }

    /** The line under a row saying how rare its luck is, e.g. "1 in 12 players is this lucky"; empty when it is ordinary. */
    public static String luckNote(StatsView.Row r) {
        if (!r.hasLuck()) return "";
        return note(r.oneIn(), r.ownHits() >= r.expected());
    }

    /** The overall line: the luck of everything counted so far; empty before any row has an expectation. */
    public static String overall(StatsView.Summary s) {
        if (s == null || Double.isNaN(s.luckRatio())) return "";
        return "Overall luck " + deviation(s.luckRatio());
    }

    /** Overall luck for the selected group of rows. */
    public static String overall(long actual, double expected) {
        return expected > 0 ? "Overall luck " + deviation(Luck.luckRatio(actual, expected)) : "";
    }

    /** The Item Find check line; empty unless the check is flagged. */
    public static String itemFindCheck(StatsView.Summary s) {
        if (s == null || !s.ifFlag()) return "";
        return "Item Find check: your drops suggest " + one(s.ifEstimate() * 100) + "% (" + one(s.ifLow() * 100)
                + " to " + one(s.ifHigh() * 100) + "%), your tracked Item Find is " + one(s.trackedItemFind()) + "%";
    }

    private static String note(long oneIn, boolean lucky) {
        if (oneIn < 2) return "";
        return "1 in " + number(oneIn) + " players is this " + (lucky ? "lucky" : "unlucky");
    }

    private static String deviation(double ratio) {
        double p = (ratio - 1) * 100;
        if (Math.abs(p) < 0.05) return "Average";
        String value = one(Math.abs(p));
        if (value.endsWith(".0")) value = value.substring(0, value.length() - 2);
        return (p > 0 ? "+" : "−") + value + "%";
    }

    private static String ratio(double v) {
        return one(v) + "×";
    }

    private static String one(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }

    private static String percent(double p) {
        String s = String.format(Locale.ROOT, "%.1f", p * 100);
        return (s.endsWith(".0") ? s.substring(0, s.length() - 2) : s) + "%";
    }

    private static String number(long n) {
        return NumberFormat.getIntegerInstance(Locale.ROOT).format(n);
    }
}
