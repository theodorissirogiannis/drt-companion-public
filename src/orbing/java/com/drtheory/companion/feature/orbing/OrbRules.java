package com.drtheory.companion.feature.orbing;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The rule sets of one item and orb type (D1): up to {@link #SETS} sets, each a target percentage per roll row
 * ({@code OrbLine.Row.rowKey}) and the mandatory (red) rows. A run stops when ANY set is met; the odds and
 * {@link OrbOdds#met} take {@link #fractionSets()} and {@link #effectiveMust()}. Pure state, no Minecraft types.
 */
public final class OrbRules {

    public static final int SETS = 5;
    /** Target steps: a click moves 5 points, shift 1. */
    public static final int STEP = 5, FINE_STEP = 1;

    private final List<Map<String, Integer>> targets = new ArrayList<>();
    private final List<Set<String>> must = new ArrayList<>();

    public OrbRules() {
        for (int i = 0; i < SETS; i++) {
            targets.add(new LinkedHashMap<>());
            must.add(new HashSet<>());
        }
    }

    /**
     * The target after a click: {@code cur} is 0 for none. A first step up starts at the buff minimum plus the step (a
     * target at the minimum is always met, so it would be a no-op) and tops out at 100; a step down to the minimum or
     * below clears the target (0).
     */
    public static int step(int cur, int delta, int minPct) {
        int min = Math.max(0, Math.min(99, minPct));
        if (delta > 0) return Math.min(100, (cur == 0 ? min : cur) + delta);
        int next = cur + delta;
        return next <= min ? 0 : next;
    }

    /**
     * {@link #step(int, int, int)} on a row with a known spread: a click moves to the next target that needs a different
     * value (several targets in one band of values give the same odds, so they are skipped); a target that needs no more
     * than the minimum already guarantees is the same as none and clears. When no other band is left it stays.
     */
    public static int step(int cur, int delta, int minPct, OrbSpread s) {
        double m = Math.max(0, Math.min(99, minPct)) / 100.0;
        // One possible value left (a 2-value ARMOR range under a 30 % minimum): every target is already guaranteed, so
        // there are no bands to snap to. Step plainly so the target can still be set (it reads as always met).
        if (s == null || s.count() <= 1 || OrbOdds.possible(s, m) <= 1) return step(cur, delta, minPct);
        int none = OrbOdds.needIndex(s, 0, m);
        int curBand = cur == 0 ? none : OrbOdds.needIndex(s, cur / 100.0, m);
        int next = step(cur, delta, minPct);
        if (delta > 0) {
            while (next > 0 && next < 100 && OrbOdds.needIndex(s, next / 100.0, m) == curBand)
                next = Math.min(100, next + delta);
        } else {
            while (next > 0 && OrbOdds.needIndex(s, next / 100.0, m) == curBand) next = step(next, delta, minPct);
        }
        if (next == 0) return 0;
        int band = OrbOdds.needIndex(s, next / 100.0, m);
        if (band == none) return 0;
        return band == curBand ? cur : next;
    }

    /** Whether a shown value's roll fraction (0..1) meets a target in percent. */
    public static boolean meets(double roll, int targetPct) {
        return targetPct > 0 && roll >= targetPct / 100.0 - 1e-9;
    }

    /** Sets the target of {@code rowKey} in {@code set} by one click; reaching 0 removes the target and its red box. */
    public void click(int set, String rowKey, int delta, int minPct) {
        click(set, rowKey, delta, minPct, null);
    }

    /** As {@link #click(int, String, int, int)} with the row's spread, so targets snap to the values they need. */
    public void click(int set, String rowKey, int delta, int minPct, OrbSpread spread) {
        int next = step(targets.get(set).getOrDefault(rowKey, 0), delta, minPct, spread);
        if (next == 0) {
            targets.get(set).remove(rowKey);
            must.get(set).remove(rowKey);
        } else {
            targets.get(set).put(rowKey, next);
        }
    }

    public void toggleMust(int set, String rowKey) {
        if (!must.get(set).remove(rowKey)) must.get(set).add(rowKey);
    }

    /** Target percent of a row, 0 = none. */
    public int target(int set, String rowKey) {
        return targets.get(set).getOrDefault(rowKey, 0);
    }

    public boolean isMust(int set, String rowKey) {
        return must.get(set).contains(rowKey);
    }

    public boolean hasTargets(int set) {
        return !targets.get(set).isEmpty();
    }

    public boolean anyTargets() {
        for (int i = 0; i < SETS; i++) if (hasTargets(i)) return true;
        return false;
    }

    /** Rows that no longer exist on the item (a new roll layout) are dropped from every set. */
    public void retain(Set<String> rowKeys) {
        for (int i = 0; i < SETS; i++) {
            targets.get(i).keySet().retainAll(rowKeys);
            must.get(i).retainAll(rowKeys);
        }
    }

    /** Targets as roll fractions (percent / 100), set by set: the shape {@code OrbOdds} takes. */
    public List<Map<String, Double>> fractionSets() {
        return fractionSets(NONE);
    }

    /** As {@link #fractionSets()} without the rows {@code skip} accepts (a set can end up empty: see {@link #metSet(Map, Predicate)}). */
    public List<Map<String, Double>> fractionSets(Predicate<String> skip) {
        List<Map<String, Double>> out = new ArrayList<>(SETS);
        for (Map<String, Integer> t : targets) {
            Map<String, Double> m = new LinkedHashMap<>();
            for (Map.Entry<String, Integer> e : t.entrySet())
                if (!skip.test(e.getKey())) m.put(e.getKey(), e.getValue() / 100.0);
            out.add(m);
        }
        return out;
    }

    /** Red rows that also have a target, set by set (a red box alone is not a rule). */
    public List<Set<String>> effectiveMust() {
        return effectiveMust(NONE);
    }

    /** As {@link #effectiveMust()} without the rows {@code skip} accepts. */
    public List<Set<String>> effectiveMust(Predicate<String> skip) {
        List<Set<String>> out = new ArrayList<>(SETS);
        for (int i = 0; i < SETS; i++) {
            Set<String> s = new HashSet<>(must.get(i));
            s.retainAll(targets.get(i).keySet());
            s.removeIf(skip);
            out.add(s);
        }
        return out;
    }

    /** The rows of {@code set} that {@code skip} accepts, with their target percent (the lines an affix finishes). */
    public Map<String, Integer> skippedTargets(int set, Predicate<String> skip) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : targets.get(set).entrySet())
            if (skip.test(e.getKey())) out.put(e.getKey(), e.getValue());
        return out;
    }

    /** Skips nothing. */
    public static final Predicate<String> NONE = k -> false;

    /** Every row's target over all sets, lowest percent when a row has several (the log's "targets"). */
    public Map<String, Integer> merged() {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map<String, Integer> t : targets)
            for (Map.Entry<String, Integer> e : t.entrySet()) out.merge(e.getKey(), e.getValue(), Math::min);
        return out;
    }

    /** The first set the rolls (rowKey to the shown value's roll fraction) meet, or -1 (the run's stop condition). */
    public int metSet(Map<String, Double> rolls) {
        return metSet(rolls, NONE);
    }

    /**
     * As {@link #metSet(Map)} over the rows {@code skip} does not accept; a set whose rows were all skipped has nothing
     * left to meet and counts as met.
     */
    public int metSet(Map<String, Double> rolls, Predicate<String> skip) {
        List<Map<String, Double>> sets = fractionSets(skip);
        List<Set<String>> m = effectiveMust(skip);
        for (int i = 0; i < SETS; i++) {
            if (!hasTargets(i)) continue;
            if (sets.get(i).isEmpty()) return i;
            if (OrbOdds.met(List.of(sets.get(i)), List.of(m.get(i)), rolls)) return i;
        }
        return -1;
    }
}
