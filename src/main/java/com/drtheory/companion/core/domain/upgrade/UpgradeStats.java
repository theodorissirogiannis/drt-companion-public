package com.drtheory.companion.core.domain.upgrade;

import com.drtheory.companion.core.domain.upgrade.UpgradeAttempt.Kind;
import com.drtheory.companion.core.domain.upgrade.UpgradeAttempt.Outcome;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The plus (+4 to +8) and Orb of Chaos tallies of a list of attempts, with 95% Wilson intervals. Pure. */
public final class UpgradeStats {

    private static final double Z = 1.96;

    /** One plus level: the tries that aimed at it and how they ended. */
    public record Level(int target, int tries, int success, int saved, int destroyed) {
        public double rate(int n) {
            return tries == 0 ? 0 : (double) n / tries;
        }
    }

    private final Map<Integer, int[]> levels = new java.util.TreeMap<>();

    /**
     * The items an Orb of Chaos was used on ({@code dr:mythic} 0, 1 and 2): a normal item cannot transcend, a mythic one cannot
     * get one more line, a red mythic one cannot transcend again but can have an augment on every line.
     */
    public enum Group {
        NORMAL,
        MYTHIC,
        RED_MYTHIC;

        /** The group of an item by its {@code dr:mythic} value: 2 or more is red mythic, 1 mythic, else normal. */
        public static Group of(int mythic) {
            return mythic >= 2 ? RED_MYTHIC : mythic > 0 ? MYTHIC : NORMAL;
        }
    }

    /** The chaos tallies of one set of items. */
    private static final class Tally {
        final Map<ChaosImprovement, Integer> improvements = new EnumMap<>(ChaosImprovement.class);
        int tries;
        int destroyed;

        void add(UpgradeAttempt a) {
            tries++;
            if (a.outcome() == Outcome.CHAOS_DESTROYED) destroyed++;
            else if (a.improvement() != null) improvements.merge(a.improvement(), 1, Integer::sum);
        }
    }

    private final Tally all = new Tally();
    private final Map<Group, Tally> groups = new EnumMap<>(Group.class);

    public UpgradeStats(List<UpgradeAttempt> attempts) {
        for (int lv = UpgradeAttempt.FIRST_COUNTED; lv <= UpgradeAttempt.LAST_COUNTED; lv++) levels.put(lv, new int[3]);
        for (UpgradeAttempt a : attempts) {
            if (a.counted()) {
                int[] c = levels.get(a.target());
                if (a.outcome() == Outcome.SUCCESS) c[0]++;
                else if (a.outcome() == Outcome.SAVED) c[1]++;
                else if (a.outcome() == Outcome.DESTROYED) c[2]++;
            } else if (a.kind() == Kind.CHAOS) {
                all.add(a);
                // A row that does not say whether the item was mythic counts in the total only.
                if (a.mythicKnown()) group(Group.of(a.mythic())).add(a);
            }
        }
    }

    /** +4 to +8, in order. */
    public List<Level> levels() {
        return levels.entrySet().stream()
                .map(e -> {
                    int[] c = e.getValue();
                    return new Level(e.getKey(), c[0] + c[1] + c[2], c[0], c[1], c[2]);
                })
                .toList();
    }

    private Tally group(Group g) {
        return groups.computeIfAbsent(g, k -> new Tally());
    }

    private Tally tally(Group g) {
        return g == null ? all : groups.getOrDefault(g, new Tally());
    }

    public int chaosTries() {
        return all.tries;
    }

    public int chaosDestroyed() {
        return all.destroyed;
    }

    /** How many surviving chaos items got each kind of change. */
    public int improved(ChaosImprovement c) {
        return improved(null, c);
    }

    /** How many surviving chaos items got any of the changes (or the fallback). */
    public int improvedTotal() {
        return improvedTotal(null);
    }

    /** The orb's uses on one group of items ({@code null}: all of them, rows of an unknown item included). */
    public int chaosTries(Group g) {
        return tally(g).tries;
    }

    public int chaosDestroyed(Group g) {
        return tally(g).destroyed;
    }

    public int improved(Group g, ChaosImprovement c) {
        return tally(g).improvements.getOrDefault(c, 0);
    }

    public int improvedTotal(Group g) {
        return tally(g).improvements.values().stream()
                .mapToInt(Integer::intValue)
                .sum();
    }

    /** The lower end of the 95% Wilson interval for {@code k} of {@code n}. */
    public static double wilsonLow(int k, int n) {
        return wilson(k, n)[0];
    }

    /** The upper end. */
    public static double wilsonHigh(int k, int n) {
        return wilson(k, n)[1];
    }

    /** Half the interval's width: the "±" next to a rate. */
    public static double plusMinus(int k, int n) {
        double[] w = wilson(k, n);
        return (w[1] - w[0]) / 2;
    }

    private static double[] wilson(int k, int n) {
        if (n == 0) return new double[] {0, 0};
        double p = (double) k / n, z2 = Z * Z;
        double centre = (p + z2 / (2 * n)) / (1 + z2 / n);
        double half = Z * Math.sqrt(p * (1 - p) / n + z2 / (4.0 * n * n)) / (1 + z2 / n);
        return new double[] {Math.max(0, centre - half), Math.min(1, centre + half)};
    }
}
