package com.drtheory.companion.core.stats;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * What the Statistics screen reads: every row of the bundled base data and of your own counts, grouped by table, with the base and own
 * counts side by side, the pooled rate and its 95% Wilson range, and the luck of each row (what you got against what the base rate and
 * your Find expected) and of all rows together. Pure.
 */
public final class StatsView {

    /**
     * One row of a table. Hits are the plain hits plus the hits on a kill with an Item Find line. {@code expected} is your own trials (each
     * weighted by the Find in effect and the elite x2) times the base rate; the luck numbers are NaN (or 0 for {@code oneIn}) when the row
     * has no base rate or none of your trials. {@code tailP} is the chance of a result at least this lucky (when above expected) or at most
     * this lucky (when below); {@code oneIn} is that chance as "1 in N".
     */
    public record Row(
            String table,
            String key,
            Map<String, String> fields,
            long baseTrials,
            long baseHits,
            long ownTrials,
            long ownHits,
            double pooledRate,
            double low,
            double high,
            double expected,
            double luckRatio,
            double tailP,
            long oneIn,
            double baseAverage,
            double ownAverage,
            long ownFindHits,
            long ownAverageSamples,
            long ownAverageTotal) {

        public Row(
                String table,
                String key,
                Map<String, String> fields,
                long baseTrials,
                long baseHits,
                long ownTrials,
                long ownHits,
                double pooledRate,
                double low,
                double high,
                double expected,
                double luckRatio,
                double tailP,
                long oneIn) {
            this(
                    table,
                    key,
                    fields,
                    baseTrials,
                    baseHits,
                    ownTrials,
                    ownHits,
                    pooledRate,
                    low,
                    high,
                    expected,
                    luckRatio,
                    tailP,
                    oneIn,
                    Double.NaN,
                    Double.NaN,
                    0,
                    0,
                    0);
        }

        /** True when the row has an expectation to compare with. */
        public boolean hasLuck() {
            return !Double.isNaN(expected);
        }
    }

    /**
     * Luck over every row with an expectation, and the Item Find check. {@code ifEstimate} is the share of your item hits that came with an
     * Item Find line (Item Find rolls again, so that share follows your Item Find); {@code ifFlag} is set when the tracked Item Find is
     * outside the 95% range of that estimate.
     */
    public record Summary(
            long actual,
            double expected,
            double luckRatio,
            double tailP,
            long oneIn,
            long ifSamples,
            double ifEstimate,
            double ifLow,
            double ifHigh,
            double trackedItemFind,
            boolean ifFlag) {}

    /** The fewest item hits the Item Find check is judged on. */
    public static final int IF_MIN_SAMPLES = 10;
    /** Below this many own trials a row's tail is binomial, above it Poisson. */
    private static final long SMALL_TRIALS = 100;

    private static final java.util.Set<String> IF_TABLES = java.util.Set.of("T1", "T2", "T5", "T9");

    private StatsView() {}

    /** The rows by table ({@code T1}..{@code T15}, in that order), each table's rows in key order; a row of your own with no base row is listed too. */
    public static Map<String, List<Row>> rows(BaseRates base, StatsModel own) {
        Map<String, Row> all = new TreeMap<>();
        for (BaseRates.Row b : base.rows().values())
            all.put(
                    b.key(),
                    make(
                            b.table(),
                            b.key(),
                            b.fields(),
                            b.trials(),
                            b.hits() + b.ifHits(),
                            effective(own, b.key()),
                            b.gems(),
                            miningGemSamples(own, b.table(), b.fields())));
        for (Map.Entry<String, StatsModel.Counts> e : own.rows().entrySet()) {
            if (all.containsKey(e.getKey()) || e.getValue().isEmpty()) continue;
            String table = StatsKey.table(e.getKey());
            Map<String, String> fields = StatsKey.fields(e.getKey());
            if ("T12".equals(table) && "gem_find_amount".equals(fields.get("kind"))) continue;
            all.put(
                    e.getKey(),
                    make(
                            table,
                            e.getKey(),
                            fields,
                            0,
                            0,
                            effective(own, e.getKey()),
                            -1,
                            miningGemSamples(own, table, fields)));
        }
        Map<String, List<Row>> out = new TreeMap<>((a, b) -> Integer.compare(number(a), number(b)));
        for (Row r : all.values())
            out.computeIfAbsent(r.table(), t -> new ArrayList<>()).add(r);
        return out;
    }

    /** Resolves split rows against their parent even when no child has been saved yet. */
    static StatsModel.Counts effective(StatsModel model, String key) {
        String table = StatsKey.table(key);
        Map<String, String> fields = StatsKey.fields(key);
        StatsModel.Counts own = model.find(key);
        if (table.equals("T3") && fields.containsKey("kind") && !"rolls_per_slime".equals(fields.get("kind"))) {
            StatsModel.Counts result = slimeTrials(model, fields.get("tier"));
            if (own != null) {
                result.hits(own.hits());
                result.ifHits(own.ifHits());
            }
            return result;
        }
        String parentKey = null;
        if (table.equals("T14") && fields.containsKey("item") && !"(chest)".equals(fields.get("item"))) {
            fields.put("item", "(chest)");
            parentKey = StatsKey.of(table, fields);
        } else if (java.util.Set.of("T4", "T5", "T10", "T11", "T12", "T13", "T15", "T16")
                .contains(table)) {
            boolean split = false;
            for (String field : java.util.List.of("item", "rarity", "outcome", "reward", "grade")) {
                if (table.equals("T10") && field.equals("grade") && "trinket".equals(fields.get("kind"))) continue;
                if (fields.remove(field) != null) {
                    split = true;
                    break;
                }
            }
            if (split) {
                if (table.equals("T4") && !"rift".equals(fields.get("kind"))) {
                    fields.clear();
                    fields.put("kind", "outcome");
                }
                if (table.equals("T15")) fields.put("kind", "ritual");
                parentKey = StatsKey.of(table, fields);
            }
        }
        if (parentKey == null) return own;
        StatsModel.Counts parent = model.find(parentKey);
        if (parent == null) return own;
        StatsModel.Counts result = new StatsModel.Counts();
        if ((table.equals("T12") || table.equals("T13")) && StatsKey.fields(key).containsKey("item")) {
            result.trials(parent.hits() + parent.ifHits());
            result.weight(result.trials());
        } else {
            result.shareTrialsOf(parent);
        }
        if (own != null) {
            result.hits(own.hits());
            result.ifHits(own.ifHits());
        }
        return result;
    }

    static StatsModel.Counts slimeTrials(StatsModel model, String tier) {
        StatsModel.Counts result = new StatsModel.Counts();
        for (boolean itemFind : new boolean[] {false, true}) {
            String key = tier == null
                    ? StatsKey.of("T3", "kind", "rolls_per_slime", "itemFind", itemFind)
                    : StatsKey.of("T3", "kind", "rolls_per_slime", "itemFind", itemFind, "tier", tier);
            StatsModel.Counts rolls = model.find(key);
            if (rolls != null) {
                result.add(rolls.hits(), 0, 0);
                result.addWeight(rolls.weight() > 0 ? rolls.weight() : rolls.hits());
            }
        }
        return result;
    }

    private static StatsModel.Counts miningGemSamples(StatsModel model, String table, Map<String, String> fields) {
        if (!"T12".equals(table) || !"gem_find".equals(fields.get("kind"))) return null;
        return model.find(StatsKey.of(table, "tier", fields.get("tier"), "kind", "gem_find_amount"));
    }

    private static Row make(
            String table,
            String key,
            Map<String, String> fields,
            long bTrials,
            long bHits,
            StatsModel.Counts own,
            long baseGems,
            StatsModel.Counts miningGems) {
        long oTrials = own == null ? 0 : own.trials();
        long oHits = own == null ? 0 : own.hits() + own.ifHits();
        double rate = Luck.pooled(bHits, bTrials, oHits, oTrials);
        double expected = Double.NaN;
        double ratio = Double.NaN;
        double tail = Double.NaN;
        long oneIn = 0;
        if (bTrials > 0 && oTrials > 0 && !"rolls_per_slime".equals(fields.get("kind"))) {
            expected = own.expectedTrials() * ((double) bHits / bTrials);
            ratio = Luck.luckRatio(oHits, expected);
            tail = tail(oHits, expected, oTrials);
            oneIn = Luck.oneIn(tail);
        }
        long n = bTrials + oTrials;
        long h = bHits + oHits;
        double[] range = n > 0 && h <= n ? Luck.wilson((int) h, (int) n) : new double[] {rate, rate};
        return new Row(
                table,
                key,
                fields,
                bTrials,
                bHits,
                oTrials,
                oHits,
                rate,
                range[0],
                range[1],
                expected,
                ratio,
                tail,
                oneIn,
                "T12".equals(table) && "gem_find".equals(fields.get("kind")) && baseGems >= 0 && bHits > 0
                        ? (double) baseGems / bHits
                        : Double.NaN,
                miningGems != null && miningGems.trials() > 0
                        ? (double) miningGems.hits() / miningGems.trials()
                        : Double.NaN,
                own == null ? 0 : own.ifHits(),
                miningGems == null ? 0 : miningGems.trials(),
                miningGems == null ? 0 : miningGems.hits());
    }

    /** The chance of {@code actual} or something more extreme in its direction, given {@code expected}. */
    static double tail(long actual, double expected, long trials) {
        boolean high = actual >= expected;
        int k = (int) Math.min(Integer.MAX_VALUE, actual);
        if (trials < SMALL_TRIALS) {
            double p = Math.min(1, expected / trials);
            return high ? Luck.binomialAtLeast(k, trials, p) : Luck.binomialAtMost(k, trials, p);
        }
        return high ? Luck.poissonAtLeast(k, expected) : Luck.poissonAtMost(k, expected);
    }

    /** The overall luck and the Item Find check; {@code trackedItemFind} is the Item Find in percent now. */
    public static Summary summary(BaseRates base, StatsModel own, double trackedItemFind) {
        long actual = 0;
        double expected = 0;
        for (List<Row> table : rows(base, own).values())
            for (Row r : table)
                if (r.hasLuck() && !(r.table().equals("T3") && r.fields().containsKey("tier"))) {
                    actual += r.ownHits();
                    expected += r.expected();
                }
        double ratio = expected > 0 ? Luck.luckRatio(actual, expected) : Double.NaN;
        double tail = expected > 0 ? tail(actual, expected, Long.MAX_VALUE) : Double.NaN;
        long ifHits = 0;
        long all = 0;
        for (Map.Entry<String, StatsModel.Counts> e : own.rows().entrySet()) {
            String table = StatsKey.table(e.getKey());
            if (!IF_TABLES.contains(table)) continue;
            if (table.equals("T9") && StatsKey.fields(e.getKey()).containsKey("area")) continue;
            ifHits += e.getValue().ifHits();
            all += e.getValue().hits() + e.getValue().ifHits();
        }
        double estimate = all > 0 ? (double) ifHits / all : Double.NaN;
        double[] range = all > 0 ? Luck.wilson((int) ifHits, (int) all) : new double[] {Double.NaN, Double.NaN};
        double tracked = Math.min(1, Math.max(0, trackedItemFind / 100));
        boolean flag = all >= IF_MIN_SAMPLES && (tracked < range[0] || tracked > range[1]);
        return new Summary(
                actual,
                expected,
                ratio,
                tail,
                expected > 0 ? Luck.oneIn(tail) : 0,
                all,
                estimate,
                range[0],
                range[1],
                trackedItemFind,
                flag);
    }

    private static int number(String table) {
        try {
            return Integer.parseInt(table.substring(1));
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }
}
