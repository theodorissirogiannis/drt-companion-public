package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.item.RangeSpread;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.IntPredicate;

/**
 * Odds of one Reforging / Divinity orb meeting the rule sets picked in the panel (pure, no Minecraft classes).
 * <p>
 * Model (D5 and measured rolls): a row (one roll; a DMG / ARMOR line has two) shows one of the finite values of its lore
 * range at its printed precision ({@link RangeSpread}: 10-12 is {10, 11, 12}). DR rolls a continuous fraction q uniform
 * in {@code [floor, 1]} and the lore shows it rounded, so the lowest and highest shown values carry half the weight of
 * the ones between. The floor is the Enchanter minimum m (0 / 15 / 30 %, D4) pushed up one step ({@link #effectiveFloor}:
 * 30 % rolls from 0.40). A value's roll % is {@code (v - lo) / (hi - lo)}; a target t needs the first value whose roll %
 * is at least t, and the row's chance is the probability mass of the values from there up.
 * <p>
 * A <b>set</b> maps rowKey to target; its red rows are mandatory. It is met when every red row meets its target and, if
 * it has non-red rows, at least one of them does; a set without red rows needs any one row; an empty set never matches.
 * The run stops when ANY set is met.
 * <p>
 * {@link #chance} is exact (D1): each targeted row's possible values are cut at the distinct needed values used for it,
 * and the products of the interval probabilities are summed over every combination of intervals that meets a set. Past
 * {@link #MAX_COMBOS} combinations it falls back to a Monte Carlo with a fixed seed ({@code Chance.exact} false).
 * Orbs to a hit are geometric: mean 1/P, and {@code ceil(ln(1-c) / ln(1-P))} orbs for confidence c.
 * <p>
 * An average row ({@code "<stat>#avg"}, {@link OrbLine#isAvg}) meets its target when the mean of its line's two roll
 * fractions does. It has no spread of its own: its two rolls are counted value by value (every possible value is its own
 * interval), so its odds stay exact, and a set may target the average together with the Low or High row of the same line.
 */
public final class OrbOdds {

    /** Largest interval combination count enumerated exactly. */
    public static final int MAX_COMBOS = 2_000_000;
    /** Monte Carlo fallback: samples and the fixed seed (so the shown odds don't flicker). */
    public static final int MC_SAMPLES = 2_000_000;

    public static final long MC_SEED = 0x0FB1_9017L;
    private static final double EPS = 1e-9;
    /** The step the Enchanter minimum is pushed up by: the rolls skip the minimum itself and start at the next step. */
    private static final double FLOOR_STEP = 0.10;

    /** @param met P(any set met) per orb; @param perSet each set alone; @param exact false when Monte Carlo */
    public record Chance(double met, double[] perSet, boolean exact) {}

    /**
     * The roll floor the Enchanter's minimum {@code min} (0..1, the setting) acts as: Dungeon Realms rolls the line's
     * fraction q uniformly in {@code [floor, 1]}. Measured on a 30 % setting: floor 0.40 (the rolls cannot fall on exactly
     * 30 %, they go to the next step, 40 %). 0 gives 0. The 15 % level has no data: it is assumed to follow the same
     * "one step up" rule, {@code min + 0.10}. Capped at 0.99.
     */
    public static double effectiveFloor(double min) {
        if (min <= 0) return 0;
        return Math.min(0.99, min + FLOOR_STEP);
    }

    /**
     * The floor a shown roll may be compared with to prove the minimum buff is off: the measured 0.40 for a 30 % setting,
     * the setting itself for any other level (whose effective floor is only assumed), so an assumption can't stop a run.
     */
    public static double provenFloor(double min) {
        if (min <= 0) return 0;
        return Math.abs(min - 0.30) < EPS ? effectiveFloor(min) : Math.min(0.99, min);
    }

    /**
     * True when a shown roll value {@code v} of a line with range {@code s} can't happen under the minimum {@code min}:
     * even rounding half a step up and a further half step for fractional true bounds, its roll fraction is below the
     * {@link #provenFloor}. Proves the Enchanter buff is not active.
     */
    public static boolean belowFloor(RangeSpread s, double v, double min) {
        int n = s.count();
        if (n <= 2) return false;
        double r = s.rollOf(v);
        return r + 1.0 / (n - 1) <= provenFloor(min) + EPS;
    }

    /**
     * The label of the first line of {@code rows} whose shown value proves the minimum {@code min} is not active
     * ({@link #belowFloor}); null when none does. Locked and average rows and rows without a shown value are skipped.
     */
    public static String buffOffRow(List<OrbLine.Row> rows, double min) {
        for (OrbLine.Row r : rows) {
            if (r.locked() || OrbLine.isAvg(r.rowKey()) || Double.isNaN(r.value())) continue;
            if (belowFloor(r.spread(), r.value(), min)) return r.label();
        }
        return null;
    }

    /** The first possible value (index) once the minimum {@code m} (0..1, the setting) removed the values below it. */
    public static int firstPossible(RangeSpread s, double m) {
        return firstIdx(s, effectiveFloor(m));
    }

    /** The first index of {@code s} that a roll in {@code [f, 1]} can round to. */
    private static int firstIdx(RangeSpread s, double f) {
        int n = s.count();
        if (n <= 1 || f <= 0) return 0;
        return (int) Math.max(0, Math.min(n - 1, Math.floor(f * (n - 1) + 0.5 + EPS)));
    }

    /** P(the shown index is below {@code i}) for a roll uniform in {@code [f, 1]} rounded onto the values of {@code s}. */
    private static double cum(RangeSpread s, int i, double f) {
        int n = s.count();
        if (n <= 1) return i <= 0 ? 0 : 1;
        if (i <= 0) return 0;
        if (i >= n) return 1;
        double edge = (i - 0.5) / (n - 1);
        return Math.max(0, Math.min(1, (edge - f) / (1 - f)));
    }

    /** P(the shown value has index in {@code [from, to)}). */
    private static double mass(RangeSpread s, int from, int to, double f) {
        return cum(s, to, f) - cum(s, from, f);
    }

    /** The first value (index) a target {@code t} (0..1) needs among the possible ones: never below the minimum's cut. */
    public static int needIndex(RangeSpread s, double t, double m) {
        return Math.max(s.firstAtLeast(t), firstPossible(s, m));
    }

    /** The value a target {@code t} (0..1) needs at least, among the possible ones. */
    public static double needValue(RangeSpread s, double t, double m) {
        return s.value(needIndex(s, t, m));
    }

    /** How many values stay possible under the minimum {@code m}. */
    public static int possible(RangeSpread s, double m) {
        return s.count() - firstPossible(s, m);
    }

    /** How many possible values meet target {@code t}. */
    public static int hits(RangeSpread s, double t, double m) {
        return s.count() - needIndex(s, t, m);
    }

    /**
     * P(one roll meets target t): the roll is uniform in {@code [floor, 1]} and shown rounded, so the lowest and highest
     * shown values carry half the weight of the ones between.
     */
    public static double atLeast(RangeSpread s, double t, double m) {
        double f = effectiveFloor(m);
        return mass(s, needIndex(s, t, m), s.count(), f);
    }

    /**
     * P(the mean of two rolls' fractions meets t), summing every pair of shown values by its probability; both rolls obey
     * the minimum.
     */
    public static double avgAtLeast(RangeSpread a, RangeSpread b, double t, double m) {
        double f = effectiveFloor(m);
        int fa = firstIdx(a, f), fb = firstIdx(b, f);
        double hit = 0;
        for (int i = fa; i < a.count(); i++) {
            double wi = mass(a, i, i + 1, f);
            for (int j = fb; j < b.count(); j++)
                if ((a.roll(i) + b.roll(j)) / 2 >= t - EPS) hit += wi * mass(b, j, j + 1, f);
        }
        return Math.min(1, hit);
    }

    /** Mean orbs to a hit, 1/P (infinity at P = 0). */
    public static double mean(double p) {
        return p > 0 ? 1 / p : Double.POSITIVE_INFINITY;
    }

    /** Orbs needed for confidence c: {@code ceil(ln(1-c) / ln(1-P))}; -1 when P is 0, 1 when P is 1. */
    public static long orbsFor(double p, double c) {
        if (p <= 0) return -1;
        if (p >= 1) return 1;
        return Math.max(1, (long) Math.ceil(Math.log(1 - c) / Math.log(1 - p)));
    }

    /**
     * True when any set is met by the current rolls ({@code rolls}: rowKey to the shown value's roll fraction 0..1). Same
     * rule as {@link #chance}; a row missing from {@code rolls} is not met. {@code must} is parallel to {@code sets}
     * (missing or null entries: no red rows).
     */
    public static boolean met(List<Map<String, Double>> sets, List<Set<String>> must, Map<String, Double> rolls) {
        Compiled c = compile(sets, must);
        for (Rule r : c.rules) {
            if (r.met(i -> {
                Double q = rolls.get(c.keys.get(i));
                return q != null && q >= r.targetOf(i) - EPS;
            })) return true;
        }
        return false;
    }

    /**
     * Chance one orb meets ANY set, and each set alone, with Enchanter minimum {@code m}. {@code spreads} maps rowKey to
     * the row's possible values; a row without one counts as {@link RangeSpread#PERCENT}.
     */
    public static Chance chance(
            double m, List<Map<String, Double>> sets, List<Set<String>> must, Map<String, RangeSpread> spreads) {
        double f = effectiveFloor(m);
        Compiled c = compile(sets, must);
        int n = c.rules.size();
        double[] per = new double[n];
        // an average row stands for its two rolls: give them row indexes too
        int targeted = c.keys.size();
        for (int i = 0; i < targeted; i++)
            if (OrbLine.isAvg(c.keys.get(i))) for (String part : OrbLine.parts(c.keys.get(i))) c.index(part);
        int rows = c.keys.size();
        int[][] avg = new int[rows][];
        for (int i = 0; i < rows; i++)
            if (OrbLine.isAvg(c.keys.get(i))) {
                String[] p = OrbLine.parts(c.keys.get(i));
                avg[i] = new int[] {c.index(p[0]), c.index(p[1])};
            }
        if (c.rules.stream().allMatch(Rule::empty)) return new Chance(0, per, true);

        RangeSpread[] sp = new RangeSpread[rows];
        int[] first = new int[rows], total = new int[rows];
        boolean[] used = new boolean[rows], fine = new boolean[rows];
        for (Rule r : c.rules)
            for (int i : r.rows()) {
                if (avg[i] == null) used[i] = true;
                else for (int u : avg[i]) used[u] = fine[u] = true;
            }
        int[][] th = new int[rows][];
        List<Integer> live = new ArrayList<>();
        double combos = 1;
        for (int i = 0; i < rows; i++) {
            sp[i] = spreads.getOrDefault(c.keys.get(i), RangeSpread.PERCENT);
            first[i] = firstIdx(sp[i], f);
            total[i] = sp[i].count();
        }
        for (Rule r : c.rules)
            for (int i : r.rows()) if (avg[i] == null) r.need.put(i, needIndex(sp[i], r.targetOf(i), m));
        for (int i = 0; i < rows; i++) {
            if (!used[i]) continue;
            final int row = i;
            // a row can carry a different target in each set that lists it
            // a roll under an average row is cut at every value, so level j is value index first + j
            th[i] = fine[i]
                    ? java.util.stream.IntStream.range(first[i] + 1, total[i]).toArray()
                    : c.rules.stream()
                            .filter(r -> r.need.containsKey(row))
                            .mapToInt(r -> r.need.get(row))
                            .filter(v -> v > first[row])
                            .distinct()
                            .sorted()
                            .toArray();
            if (th[i].length > 0) {
                live.add(i);
                combos *= th[i].length + 1;
            }
        }

        if (combos <= MAX_COMBOS) {
            int[] level = new int[rows];
            double[] hit = new double[1];
            enumerate(c, first, total, th, live, 0, 1.0, level, per, hit, sp, avg, f);
            return new Chance(Math.min(1, hit[0]), per, true);
        }

        Random rnd = new Random(MC_SEED);
        int[] idx = new int[rows];
        long any = 0;
        long[] cnt = new long[n];
        for (int s = 0; s < MC_SAMPLES; s++) {
            for (int i = 0; i < rows; i++) if (used[i]) idx[i] = sampleIdx(sp[i], f, rnd);
            boolean a = false;
            for (int k = 0; k < n; k++) {
                Rule r = c.rules.get(k);
                if (r.met(i -> avg[i] == null ? idx[i] >= r.need.get(i) : avgMet(sp, avg[i], idx, r.targetOf(i)))) {
                    cnt[k]++;
                    a = true;
                }
            }
            if (a) any++;
        }
        for (int k = 0; k < n; k++) per[k] = cnt[k] / (double) MC_SAMPLES;
        return new Chance(any / (double) MC_SAMPLES, per, false);
    }

    private static void enumerate(
            Compiled c,
            int[] first,
            int[] total,
            int[][] th,
            List<Integer> live,
            int at,
            double prob,
            int[] level,
            double[] per,
            double[] hit,
            RangeSpread[] sp,
            int[][] avg,
            double f) {
        if (at == live.size()) {
            boolean any = false;
            int[] idx = new int[level.length];
            for (int i = 0; i < idx.length; i++) idx[i] = first[i] + level[i];
            for (int k = 0; k < c.rules.size(); k++) {
                Rule r = c.rules.get(k);
                if (r.met(i -> avg[i] == null
                        ? level[i] >= r.required(i, th[i], first[i])
                        : avgMet(sp, avg[i], idx, r.targetOf(i)))) {
                    per[k] += prob;
                    any = true;
                }
            }
            if (any) hit[0] += prob;
            return;
        }
        int row = live.get(at);
        int[] t = th[row];
        for (int j = 0; j <= t.length; j++) {
            int lo = j == 0 ? first[row] : t[j - 1], hi = j == t.length ? total[row] : t[j];
            if (hi <= lo) continue;
            level[row] = j;
            enumerate(c, first, total, th, live, at + 1, prob * mass(sp[row], lo, hi, f), level, per, hit, sp, avg, f);
        }
        level[row] = 0;
    }

    /** One shown value index of a roll uniform in {@code [f, 1]}. */
    private static int sampleIdx(RangeSpread s, double f, Random rnd) {
        int n = s.count();
        if (n <= 1) return 0;
        double q = f + rnd.nextDouble() * (1 - f);
        return (int) Math.max(0, Math.min(n - 1, Math.floor(q * (n - 1) + 0.5)));
    }

    /** Whether the mean of the fractions of the two rolls {@code parts} at value indexes {@code idx} meets {@code t}. */
    private static boolean avgMet(RangeSpread[] sp, int[] parts, int[] idx, double t) {
        return (sp[parts[0]].roll(idx[parts[0]]) + sp[parts[1]].roll(idx[parts[1]])) / 2 >= t - EPS;
    }

    // ---- rule code shared by met() and chance() ----

    /** One compiled set: row indexes, red ones apart, the target per row index and (in chance()) the needed value index. */
    private static final class Rule {
        final int[] red, other;
        final Map<Integer, Double> target = new LinkedHashMap<>();
        final Map<Integer, Integer> need = new LinkedHashMap<>();

        Rule(int[] red, int[] other) {
            this.red = red;
            this.other = other;
        }

        boolean empty() {
            return red.length + other.length == 0;
        }

        int[] rows() {
            int[] a = Arrays.copyOf(red, red.length + other.length);
            System.arraycopy(other, 0, a, red.length, other.length);
            return a;
        }

        double targetOf(int i) {
            return target.get(i);
        }

        /** Level of row i that meets this set's target: 0 when the need is at the first possible value, else 1 + its index among the cuts. */
        int required(int i, int[] th, int first) {
            int v = need.get(i);
            if (v <= first) return 0;
            return 1 + Arrays.binarySearch(th, v);
        }

        /** The one rule: all red rows ok AND (no other rows, or at least one other ok); no rows at all never matches. */
        boolean met(IntPredicate ok) {
            if (empty()) return false;
            for (int i : red) if (!ok.test(i)) return false;
            if (other.length == 0) return true;
            for (int i : other) if (ok.test(i)) return true;
            return false;
        }
    }

    private static final class Compiled {
        final List<String> keys = new ArrayList<>();
        final Map<String, Integer> index = new LinkedHashMap<>();
        final List<Rule> rules = new ArrayList<>();

        /** The row index of {@code key}, added when new. */
        int index(String key) {
            return index.computeIfAbsent(key, k -> {
                keys.add(k);
                return keys.size() - 1;
            });
        }
    }

    private static Compiled compile(List<Map<String, Double>> sets, List<Set<String>> must) {
        Compiled c = new Compiled();
        for (int s = 0; s < sets.size(); s++) {
            Map<String, Double> set = sets.get(s);
            Set<String> red = must != null && s < must.size() && must.get(s) != null ? must.get(s) : Set.of();
            List<Integer> r = new ArrayList<>(), o = new ArrayList<>();
            Map<Integer, Double> tg = new LinkedHashMap<>();
            for (Map.Entry<String, Double> e : set.entrySet()) {
                int i = c.index(e.getKey());
                (red.contains(e.getKey()) ? r : o).add(i);
                tg.put(i, Math.min(1, e.getValue()));
            }
            Rule rule = new Rule(
                    r.stream().mapToInt(Integer::intValue).toArray(),
                    o.stream().mapToInt(Integer::intValue).toArray());
            rule.target.putAll(tg);
            c.rules.add(rule);
        }
        return c;
    }

    private OrbOdds() {}
}
