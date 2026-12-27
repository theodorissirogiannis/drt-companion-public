package com.drtheory.companion.core.domain.augment;

import com.drtheory.companion.core.rules.TargetSets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Augment odds for the smith's info box: what one augment roll does, and the chance a roll meets the rule sets picked in the panel.
 * <p>
 * The model (checked against 52,538 logged rolls, 2026-11-29; the odds themselves are fixed, see {@link #DR}): a roll lands K augments with P(K = k) = q_k, whatever
 * the item; those K go to K different bonus stats picked uniformly from the item's n (each stat of a 5-stat sword got
 * 25.6–26.1 % of all augments); each augment's rarity is drawn on its own with p_r — the same split for a 1-, 2- or
 * 3-augment roll, and pairs match p_a·p_b. A Mythic item rolls only Mythic augments. So for a set of m red rows only,
 * needing rarities t_1..t_m:
 * <pre>
 *   P(met) = Σ_k q_k · C(n−m, k−m) / C(n, k) · Π_i S(t_i),   S(t) = Σ_{r ≥ t} p_r
 * </pre>
 * — the hypergeometric chance that the k augments include all m targeted stats, times each one rolling its rarity or
 * better. Sets with other rows (one of them must hit too), sets without red rows (any target counts) and several sets together (the run stops at ANY of them, and sets
 * share stats) don't factor like that, so {@link #chance} sums exactly over every stat subset and rarity outcome of
 * the targeted stats (at most 6 stats → C(6,k) subsets × 5^targets, small). A roll lands at most 4 augments on any
 * item; counts above n are folded onto n (an item can't land more augments than it has stats). Rolls to a hit are geometric: mean 1/P, and ⌈ln(1−c) / ln(1−P)⌉ rolls
 * for confidence c.
 */
public final class AugmentOdds {

    /** A smith roll lands at most 4 augments, even on a 5- or 6-stat item (5 Legendary only from a Fated Tablet). */
    public static final int MAX_AUGMENTS = 4;

    /** p_r per augment (index 1 Common … 5 Legendary) and q_k per roll (index 1..6). */
    public final double[] rarity = new double[7], count = new double[7];

    private AugmentOdds(double[] rarity, double[] count) {
        System.arraycopy(rarity, 0, this.rarity, 0, 7);
        System.arraycopy(count, 0, this.count, 0, 7);
    }

    /**
     * The odds used everywhere (figures from recorded runs, rounded): 50/20/15/10/5 % rarity per augment,
     * 75/20/4/1 % for 1/2/3/4 augments per roll. The log measured 50.3/19.6/15.0/10.0/5.1 and 76.1/19.0/4.0/0.9.
     */
    public static final AugmentOdds DR =
            new AugmentOdds(new double[] {0, .50, .20, .15, .10, .05, 0}, new double[] {0, .75, .20, .04, .01, 0, 0});

    /** q_k for an item with n bonus stats: counts above n folded onto n. */
    public double[] countFor(int n) {
        double[] q = new double[7];
        for (int k = 1; k <= 6; k++) q[Math.max(1, Math.min(Math.min(n, MAX_AUGMENTS), k))] += count[k];
        return q;
    }

    /** S(t): one augment rolls rarity t or better (Mythic items: always Mythic). */
    public double atLeast(int t, boolean mythic) {
        if (mythic) return 1;
        double s = 0;
        for (int r = Math.max(1, t); r <= 5; r++) s += rarity[r];
        return s;
    }

    /** One set's or several sets' odds for one roll. */
    public static final class Chance {
        /** The roll meets it; its augments land where it needs them (all red rows, or any target); the rarities then. */
        public final double met, placed;

        Chance(double met, double placed) {
            this.met = met;
            this.placed = placed;
        }

        public double rarities() {
            return placed > 0 ? met / placed : 0;
        }
    }

    /**
     * Chance one roll meets ANY of the given sets (each: target rarity per stat, red rows) on an item with these bonus
     * stats. Same rule as the panel: every red row plus one of the others (if any); without red rows, any one target.
     */
    public Chance chance(List<String> stats, List<Map<String, Integer>> sets, List<Set<String>> must, boolean mythic) {
        int n = stats.size();
        List<Integer> live = new ArrayList<>();
        for (int i = 0; i < sets.size(); i++) if (!sets.get(i).isEmpty()) live.add(i);
        if (n == 0 || live.isEmpty()) return new Chance(0, 0);
        double[] q = countFor(n);
        double met = 0, placed = 0;
        for (int mask = 1; mask < (1 << n); mask++) {
            int k = Integer.bitCount(mask);
            if (k > MAX_AUGMENTS || q[k] == 0) continue;
            double w = q[k] / binom(n, k);
            // Stats in this subset that some set targets: their rarity outcomes are enumerated.
            List<String> rel = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                if ((mask & (1 << i)) == 0) continue;
                for (int s : live)
                    if (sets.get(s).containsKey(stats.get(i))) {
                        rel.add(stats.get(i));
                        break;
                    }
            }
            boolean place = false;
            for (int s : live)
                if (placed(sets.get(s), must.get(s), mask, stats)) {
                    place = true;
                    break;
                }
            if (place) placed += w;
            if (!place) continue; // no set can be met without its stats augmented
            met += w * rarityMet(rel, sets, must, live, mythic);
        }
        return new Chance(met, placed);
    }

    /** The subset holds what the set needs augmented: every red row and, if it has others, one of them; no red: any target. */
    private static boolean placed(Map<String, Integer> targets, Set<String> must, int mask, List<String> stats) {
        boolean anyOther = false, otherIn = false;
        for (String k : targets.keySet()) {
            int i = stats.indexOf(k);
            boolean in = i >= 0 && (mask & (1 << i)) != 0;
            if (must.contains(k)) {
                if (!in) return false;
            } else {
                anyOther = true;
                otherIn |= in;
            }
        }
        return !anyOther || otherIn;
    }

    /** Σ over the rarities of the augmented targeted stats of P(outcome) · [some set met]. */
    private double rarityMet(
            List<String> rel,
            List<Map<String, Integer>> sets,
            List<Set<String>> must,
            List<Integer> live,
            boolean mythic) {
        int m = rel.size(), levels = mythic ? 1 : 5;
        int[] r = new int[m];
        double total = 0;
        Map<String, Integer> a = new LinkedHashMap<>();
        for (int idx = 0, all = (int) Math.pow(levels, m); idx < all; idx++) {
            double p = 1;
            a.clear();
            for (int i = 0, v = idx; i < m; i++, v /= levels) {
                r[i] = mythic ? 6 : 1 + v % levels;
                p *= mythic ? 1 : rarity[r[i]];
                a.put(rel.get(i), r[i]);
            }
            if (p == 0) continue;
            for (int s : live)
                if (TargetSets.setMet(sets.get(s), must.get(s), (key, need) -> a.getOrDefault(key, 0) >= need)) {
                    total += p;
                    break;
                }
        }
        return total;
    }

    private static double binom(int n, int k) {
        if (k < 0 || k > n) return 0;
        double b = 1;
        for (int i = 1; i <= k; i++) b = b * (n - k + i) / i;
        return b;
    }

    /** Rolls needed to hit with chance c (geometric): ⌈ln(1−c) / ln(1−p)⌉; -1 when p is 0. */
    public static long rollsFor(double p, double c) {
        if (p <= 0) return -1;
        if (p >= 1) return 1;
        return (long) Math.ceil(Math.log(1 - c) / Math.log(1 - p));
    }
}
