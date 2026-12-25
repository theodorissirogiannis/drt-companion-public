package com.drtheory.companion.feature.orbing;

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
 * Model (D5, the spread only): a row (one roll; a DMG / ARMOR line has two) can show the finite set of values of its
 * lore range at its printed precision ({@link OrbSpread}: 10-12 is {10, 11, 12}), each equally likely. A value's roll %
 * is {@code (v - lo) / (hi - lo)}. The Enchanter minimum m (0 / 15 / 30 %, D4) removes every value whose roll % is below
 * m. A target t needs the first value whose roll % is at least t, so with {@code K} possible values of which {@code k}
 * reach it, the row's chance is {@code k / K}; every target inside one band of values gives the same chance.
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

    /** @param met P(any set met) per orb; @param perSet each set alone; @param exact false when Monte Carlo */
    public record Chance(double met, double[] perSet, boolean exact) {}

    /** The first possible value (index) once the minimum {@code m} (0..1) removed the values below it. */
    public static int firstPossible(OrbSpread s, double m) {
        return s.firstAtLeast(Math.max(0, Math.min(0.99, m)));
    }

    /** The first value (index) a target {@code t} (0..1) needs among the possible ones: never below the minimum's cut. */
    public static int needIndex(OrbSpread s, double t, double m) {
        return Math.max(s.firstAtLeast(t), firstPossible(s, m));
    }

    /** The value a target {@code t} (0..1) needs at least, among the possible ones. */
    public static double needValue(OrbSpread s, double t, double m) {
        return s.value(needIndex(s, t, m));
    }

    /** How many values stay possible under the minimum {@code m}. */
    public static int possible(OrbSpread s, double m) {
        return s.count() - firstPossible(s, m);
    }

    /** How many possible values meet target {@code t}. */
    public static int hits(OrbSpread s, double t, double m) {
        return s.count() - needIndex(s, t, m);
    }

    /** P(one roll meets target t): hits / possible values. */
    public static double atLeast(OrbSpread s, double t, double m) {
        return hits(s, t, m) / (double) possible(s, m);
    }

    /** P(the mean of two rolls' fractions meets t), counting every pair of possible values; both rolls obey the minimum. */
    public static double avgAtLeast(OrbSpread a, OrbSpread b, double t, double m) {
        int fa = firstPossible(a, m), fb = firstPossible(b, m);
        long hit = 0, all = 0;
        for (int i = fa; i < a.count(); i++)
            for (int j = fb; j < b.count(); j++) {
                all++;
                if ((a.roll(i) + b.roll(j)) / 2 >= t - EPS) hit++;
            }
        return all == 0 ? 0 : hit / (double) all;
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
     * the row's possible values; a row without one counts as {@link OrbSpread#PERCENT}.
     */
    public static Chance chance(
            double m, List<Map<String, Double>> sets, List<Set<String>> must, Map<String, OrbSpread> spreads) {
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

        OrbSpread[] sp = new OrbSpread[rows];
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
            sp[i] = spreads.getOrDefault(c.keys.get(i), OrbSpread.PERCENT);
            first[i] = firstPossible(sp[i], m);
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
            enumerate(c, first, total, th, live, 0, 1.0, level, per, hit, sp, avg);
            return new Chance(Math.min(1, hit[0]), per, true);
        }

        Random rnd = new Random(MC_SEED);
        int[] idx = new int[rows];
        long any = 0;
        long[] cnt = new long[n];
        for (int s = 0; s < MC_SAMPLES; s++) {
            for (int i = 0; i < rows; i++) if (used[i]) idx[i] = first[i] + rnd.nextInt(total[i] - first[i]);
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
            OrbSpread[] sp,
            int[][] avg) {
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
        int possible = total[row] - first[row];
        for (int j = 0; j <= t.length; j++) {
            int lo = j == 0 ? first[row] : t[j - 1], hi = j == t.length ? total[row] : t[j];
            if (hi <= lo) continue;
            level[row] = j;
            enumerate(c, first, total, th, live, at + 1, prob * (hi - lo) / possible, level, per, hit, sp, avg);
        }
        level[row] = 0;
    }

    /** Whether the mean of the fractions of the two rolls {@code parts} at value indexes {@code idx} meets {@code t}. */
    private static boolean avgMet(OrbSpread[] sp, int[] parts, int[] idx, double t) {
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
