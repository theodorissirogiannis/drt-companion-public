package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.item.RangeSpread;
import com.drtheory.companion.core.rules.TargetSets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * Imprinted (locked) lines under Reforge and Divinity, and the Divinity tab's "Imprint" plan. An imprinted line keeps its
 * value, so it is no longer a roll: a target on it is met or never met, and the odds cover only the free lines. With
 * the plan on, the hardest target line of the set (the lowest chance per orb) is imprinted as soon as one orb rolls it at
 * its target, because the imprint then keeps that value while the orbs go on for the other lines. Pure: rows, targets and
 * the buff minimum in, decisions out.
 */
public final class ImprintFirst {

    private static final double EPS = 1e-9;

    private ImprintFirst() {}

    /** The line to imprint: its row, stat (the Enchanter's type id), label, chance per orb to meet its target and the target. */
    public record Pick(String rowKey, String stat, String label, double p, double target) {}

    /** Rule sets with the locked rows taken out; {@code dead[i]}: set i can never be met (a locked row is below its target). */
    public record Adjusted(List<Map<String, Double>> sets, List<Set<String>> must, boolean[] dead) {}

    /** rowKey to the shown roll fraction of every locked row. */
    public static Map<String, Double> lockedNow(List<OrbLine.Row> rows) {
        Map<String, Double> out = new LinkedHashMap<>();
        for (OrbLine.Row r : rows) if (r.locked()) out.put(r.rowKey(), r.now());
        return out;
    }

    /** Whether any row is locked (the item has an imprint). */
    static boolean imprinted(List<OrbLine.Row> rows) {
        for (OrbLine.Row r : rows) if (r.locked()) return true;
        return false;
    }

    private static boolean lockedMet(Map<String, Double> locked, String key, double target) {
        return locked.get(key) >= Math.min(1, target) - EPS;
    }

    /**
     * Whether a set can still be met when every free row may roll anything: a locked row must meet its target (a red one
     * always, an "any one of the others" row only when no other row can). An empty set counts as reachable (it is met).
     */
    static boolean reachable(Map<String, Double> targets, Set<String> must, Map<String, Double> locked) {
        if (targets.isEmpty()) return true;
        return TargetSets.setMet(targets, must, (k, t) -> !locked.containsKey(k) || lockedMet(locked, k, t));
    }

    /**
     * The sets without their locked rows: a met red row drops out, a met row of the "others" settles all of them, a locked
     * "other" below its target can't help and drops out. A set that can never be met comes back empty and marked dead; a
     * set left empty otherwise is already met.
     */
    public static Adjusted adjust(List<Map<String, Double>> sets, List<Set<String>> must, Map<String, Double> locked) {
        List<Map<String, Double>> outSets = new ArrayList<>(sets.size());
        List<Set<String>> outMust = new ArrayList<>(sets.size());
        boolean[] dead = new boolean[sets.size()];
        for (int i = 0; i < sets.size(); i++) {
            Map<String, Double> t = sets.get(i);
            Set<String> red = i < must.size() && must.get(i) != null ? must.get(i) : Set.of();
            if (!reachable(t, red, locked)) {
                dead[i] = true;
                outSets.add(Map.of());
                outMust.add(Set.of());
                continue;
            }
            boolean otherMet = false;
            for (Map.Entry<String, Double> e : t.entrySet())
                if (!red.contains(e.getKey())
                        && locked.containsKey(e.getKey())
                        && lockedMet(locked, e.getKey(), e.getValue())) otherMet = true;
            Map<String, Double> kept = new LinkedHashMap<>();
            Set<String> keptRed = new java.util.LinkedHashSet<>();
            for (Map.Entry<String, Double> e : t.entrySet()) {
                String k = e.getKey();
                if (locked.containsKey(k)) continue;
                if (red.contains(k)) keptRed.add(k);
                else if (otherMet) continue;
                kept.put(k, e.getValue());
            }
            outSets.add(kept);
            outMust.add(keptRed);
        }
        return new Adjusted(outSets, outMust, dead);
    }

    /**
     * The label of a locked row below its target when no set with targets can be met any more, else null: the reason Start
     * refuses. Sets are given as {@link OrbRules#fractionSets(Predicate)} and {@link OrbRules#effectiveMust(Predicate)}.
     */
    static @Nullable String blocked(
            List<Map<String, Double>> sets, List<Set<String>> must, List<OrbLine.Row> rows, OrbRules rules) {
        Map<String, Double> locked = lockedNow(rows);
        if (locked.isEmpty()) return null;
        String first = null;
        for (int i = 0; i < sets.size(); i++) {
            if (!rules.hasTargets(i)) continue;
            Set<String> red = i < must.size() ? must.get(i) : Set.of();
            if (reachable(sets.get(i), red, locked)) return null;
            if (first == null)
                for (OrbLine.Row r : rows)
                    if (r.locked()
                            && sets.get(i).containsKey(r.rowKey())
                            && !lockedMet(locked, r.rowKey(), sets.get(i).get(r.rowKey()))) {
                        first = r.label();
                        break;
                    }
        }
        return first;
    }

    /**
     * The hardest target line of one set: among its free (not locked, not average) rows with a target the one with the
     * lowest chance per orb of meeting it. Null with fewer than two open target rows, or when no row can be rolled to its
     * target at all.
     */
    static @Nullable Pick hardest(List<OrbLine.Row> rows, Map<String, Double> targets, double min) {
        int open = 0;
        Pick best = null;
        for (OrbLine.Row r : rows) {
            Double t = targets.get(r.rowKey());
            if (t == null || r.locked()) continue;
            open++;
            if (OrbLine.isAvg(r.rowKey())) continue;
            double p = OrbOdds.atLeast(r.spread(), t, min);
            if (p > 0 && (best == null || p < best.p()))
                best = new Pick(r.rowKey(), DivinityAffixes.stat(r.rowKey()), r.label(), p, t);
        }
        return open >= 2 ? best : null;
    }

    /**
     * The settle decision of a run with the plan on: the line to imprint now, or null to go on. Needs the switch on, no
     * imprint on the item, the set not met and the new roll of the hardest line at its target.
     */
    static @Nullable Pick decide(
            boolean on, List<OrbLine.Row> rows, boolean met, Map<String, Double> targets, double min) {
        if (!on || met || imprinted(rows)) return null;
        Pick p = hardest(rows, targets, min);
        if (p == null) return null;
        for (OrbLine.Row r : rows) if (r.rowKey().equals(p.rowKey()) && r.now() >= p.target() - EPS) return p;
        return null;
    }

    /**
     * Expected orbs when {@code pick} is imprinted at its first hit: 1/p of the line, then the orbs for the rest of the
     * set with that line locked at its target (0 when the lock already meets the set).
     */
    static double orbsImprintFirst(
            Pick pick, Map<String, Double> targets, Set<String> must, List<OrbLine.Row> rows, double min) {
        Adjusted a = adjust(List.of(targets), List.of(must), Map.of(pick.rowKey(), 1.0));
        double rest = 0;
        if (!a.sets().get(0).isEmpty()) {
            Map<String, RangeSpread> spreads = new LinkedHashMap<>();
            for (OrbLine.Row r : rows) spreads.put(r.rowKey(), r.spread());
            double p = OrbOdds.chance(min, a.sets(), a.must(), spreads).perSet()[0];
            rest = p > 0 ? 1 / p : Double.POSITIVE_INFINITY;
        }
        return 1 / pick.p() + rest;
    }

    /**
     * The two odds rows under a set's chance: the orbs without the imprint (from {@code pSet}) and with the hardest line
     * imprinted first. Empty when there is no such line.
     */
    public static List<String[]> oddsRows(
            List<OrbLine.Row> rows, Map<String, Double> targets, Set<String> must, double pSet, double min) {
        if (imprinted(rows)) return List.of();
        Pick pick = hardest(rows, targets, min);
        if (pick == null) return List.of();
        double with = orbsImprintFirst(pick, targets, must, rows, min);
        List<String[]> out = new ArrayList<>(2);
        out.add(new String[] {"§7Without imprint", orbs(pSet > 0 ? 1 / pSet : Double.POSITIVE_INFINITY, false)});
        out.add(new String[] {"§7Imprint " + pick.label() + " first", orbs(with, true)});
        return out;
    }

    private static String orbs(double n, boolean imprint) {
        if (Double.isInfinite(n)) return "§cnever";
        return "§f≈ " + String.format(Locale.ROOT, "%,d", Math.max(1, Math.round(n))) + " orbs"
                + (imprint ? " + 1 imprint" : "");
    }
}
