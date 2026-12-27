package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.item.RangeSpread;
import com.drtheory.companion.core.rules.TargetSets;
import java.util.ArrayList;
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

    public static final int SETS = TargetSets.SETS;
    /** Target steps: a click moves 5 points, shift 1. */
    public static final int STEP = 5, FINE_STEP = 1;

    private final TargetSets<Integer> sets = new TargetSets<>();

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
    public static int step(int cur, int delta, int minPct, RangeSpread s) {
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

    /** The targets and red boxes of every set as JSON (the helper's remembered setup). */
    public com.google.gson.JsonObject toJson() {
        return sets.toJson(com.google.gson.JsonPrimitive::new);
    }

    /** Replaces every set with what {@link #toJson()} wrote; a target outside 1..100 is dropped. */
    public void fromJson(com.google.gson.JsonObject in) {
        sets.fromJson(in, e -> {
            int v = e.getAsInt();
            return v >= 1 && v <= 100 ? v : null;
        });
    }

    /** Empties every set. */
    public void clear() {
        sets.clear();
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
    public void click(int set, String rowKey, int delta, int minPct, RangeSpread spread) {
        int next = step(sets.targets(set).getOrDefault(rowKey, 0), delta, minPct, spread);
        if (next == 0) sets.remove(set, rowKey);
        else sets.targets(set).put(rowKey, next);
    }

    public void toggleMust(int set, String rowKey) {
        sets.toggleMust(set, rowKey);
    }

    /** Target percent of a row, 0 = none. */
    public int target(int set, String rowKey) {
        return sets.targets(set).getOrDefault(rowKey, 0);
    }

    public boolean isMust(int set, String rowKey) {
        return sets.must(set).contains(rowKey);
    }

    public boolean hasTargets(int set) {
        return sets.hasTargets(set);
    }

    public boolean anyTargets() {
        return sets.anyTargets();
    }

    /** Rows that no longer exist on the item (a new roll layout) are dropped from every set. */
    public void retain(Set<String> rowKeys) {
        sets.retain(rowKeys);
    }

    /** Targets as roll fractions (percent / 100), set by set: the shape {@code OrbOdds} takes. */
    public List<Map<String, Double>> fractionSets() {
        return fractionSets(NONE);
    }

    /** As {@link #fractionSets()} without the rows {@code skip} accepts (a set can end up empty: see {@link #metSet(Map, Predicate)}). */
    public List<Map<String, Double>> fractionSets(Predicate<String> skip) {
        List<Map<String, Double>> out = new ArrayList<>(SETS);
        for (int i = 0; i < SETS; i++) {
            Map<String, Integer> t = sets.targets(i);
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
            Set<String> s = sets.effectiveMust(i);
            s.removeIf(skip);
            out.add(s);
        }
        return out;
    }

    /** The rows of {@code set} that {@code skip} accepts, with their target percent (the lines an affix finishes). */
    public Map<String, Integer> skippedTargets(int set, Predicate<String> skip) {
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : sets.targets(set).entrySet())
            if (skip.test(e.getKey())) out.put(e.getKey(), e.getValue());
        return out;
    }

    /** Skips nothing. */
    public static final Predicate<String> NONE = k -> false;

    /** Every row's target over all sets, lowest percent when a row has several (the log's "targets"). */
    public Map<String, Integer> merged() {
        return sets.merged(Math::min);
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
        return sets.metSet(
                (key, pct) -> {
                    Double q = rolls.get(key);
                    return q != null && q >= Math.min(1, pct / 100.0) - 1e-9;
                },
                skip);
    }
}
