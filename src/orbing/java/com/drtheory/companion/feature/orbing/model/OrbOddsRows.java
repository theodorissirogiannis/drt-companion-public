package com.drtheory.companion.feature.orbing.model;

import static com.drtheory.companion.ui.PanelDraw.pct;

import com.drtheory.companion.core.domain.OrbType;
import com.drtheory.companion.core.domain.item.RangeSpread;
import com.drtheory.companion.core.domain.orbing.BonusRules;
import com.drtheory.companion.feature.orbing.DivinityAffixes;
import com.drtheory.companion.feature.orbing.DivinitySteps;
import com.drtheory.companion.feature.orbing.ImprintFirst;
import com.drtheory.companion.feature.orbing.OrbItem;
import com.drtheory.companion.feature.orbing.OrbLine;
import com.drtheory.companion.feature.orbing.OrbOdds;
import com.drtheory.companion.feature.orbing.OrbRules;
import com.drtheory.companion.ui.OddsBox;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/** The Orbing odds box (pure): its rows for the marked item, and the chance per orb kept until its inputs change. */
public final class OrbOddsRows {

    private String oddsKey = "";
    private OrbOdds.Chance oddsChance;

    /** The chance per orb for the rule sets, cached until they, the minimum or the item's ranges change. */
    public OrbOdds.Chance chanceFor(
            double min, List<Map<String, Double>> sets, List<Set<String>> must, Map<String, RangeSpread> spreads) {
        String key = min + "|" + sets + "|" + must + "|" + spreads;
        if (!key.equals(oddsKey)) {
            oddsKey = key;
            oddsChance = OrbOdds.chance(min, sets, must, spreads);
        }
        return oddsChance;
    }

    /** The odds box's rows ({left, right}; right null = heading / text) for the marked item under the current rule sets; {@code min} is the enchanter's minimum as a fraction and {@code minPct} as a percentage. */
    public List<String[]> rows(OrbItem item, OrbRules rules, int activeSet, OrbType type, double min, int minPct) {
        return rows(item, rules, activeSet, type, min, minPct, false);
    }

    /**
     * As {@link #rows(OrbItem, OrbRules, int, OrbType, double, int)}; with {@code affixes} the rows an affix converts are
     * not Divinity targets: the odds cover the other rows (a set left with none is certain) and each set lists the
     * expected affix uses of those rows.
     */
    public List<String[]> rows(
            OrbItem item, OrbRules rules, int activeSet, OrbType type, double min, int minPct, boolean affixes) {
        return rows(item, rules, activeSet, type, min, minPct, affixes, false);
    }

    /**
     * As {@link #rows(OrbItem, OrbRules, int, OrbType, double, int, boolean)}; with {@code imprint} (Divinity) the active
     * set also lists the orbs without the imprint and with the hardest line imprinted first.
     */
    public List<String[]> rows(
            OrbItem item,
            OrbRules rules,
            int activeSet,
            OrbType type,
            double min,
            int minPct,
            boolean affixes,
            boolean imprint) {
        BonusRules br = BonusRules.get();
        Predicate<String> skip = DivinityAffixes.skipFor(affixes);
        List<String[]> rows = new ArrayList<>();
        rows.add(OddsBox.section("ROLL PER ORB", type.label));
        rows.add(new String[] {"§7Enchanter minimum", minPct == 0 ? "§f0% §8(none)" : "§f" + minPct + "%"});
        if (item.rows().isEmpty()) {
            rows.add(new String[] {"§8mark an item with " + type.label + " lines", null});
            return rows;
        }
        Map<String, OrbLine.Row> byKey = new LinkedHashMap<>();
        for (OrbLine.Row r : item.rows()) byKey.put(r.rowKey(), r);
        List<Map<String, Double>> sets = rules.fractionSets(skip);
        List<Set<String>> must = rules.effectiveMust(skip);
        Map<String, RangeSpread> spreads = item.spreads();
        // Each targeted row once, at the easiest target any set gives it: the value it needs and how many values reach
        // it.
        for (Map.Entry<String, Integer> e : rules.merged().entrySet()) {
            OrbLine.Row r = byKey.get(e.getKey());
            if (r == null || skip.test(e.getKey())) continue;
            double t = e.getValue() / 100.0;
            RangeSpread sp = r.spread();
            if (OrbLine.isAvg(r.rowKey())) {
                String[] p = OrbLine.parts(r.rowKey());
                RangeSpread lo = spreads.get(p[0]), hi = spreads.get(p[1]);
                if (lo == null || hi == null) continue;
                rows.add(new String[] {
                    "§f" + r.label() + " §7≥ " + e.getValue() + "%", "§f" + pct(OrbOdds.avgAtLeast(lo, hi, t, min))
                });
                rows.add(new String[] {"§7  mean of Low % and High %", null});
                continue;
            }
            rows.add(new String[] {
                "§f" + r.label() + " §7≥ " + sp.format(OrbOdds.needValue(sp, t, min)) + " §8(" + e.getValue() + "%)",
                "§f" + pct(OrbOdds.atLeast(sp, t, min))
            });
            rows.add(new String[] {
                "§7  " + OrbOdds.hits(sp, t, min) + " of " + OrbOdds.possible(sp, min) + " values", null
            });
        }
        rows.add(OddsBox.section("YOUR SETS", "on " + item.lines().size() + " lines"));
        int met = rules.metSet(item.rolls(), skip);
        if (met >= 0) rows.add(new String[] {"§aTargets already met", "Set " + (met + 1)});
        // a locked (imprinted) line keeps its value: it is no roll, and a set it can't meet is never met
        ImprintFirst.Adjusted adj = ImprintFirst.adjust(sets, must, ImprintFirst.lockedNow(item.rows()));
        OrbOdds.Chance c = withSkippedSets(chanceFor(min, adj.sets(), adj.must(), spreads), rules, adj);
        int used = 0;
        for (int i = 0; i < OrbRules.SETS; i++) {
            if (!rules.hasTargets(i)) continue;
            used++;
            int n = sets.get(i).size(), red = must.get(i).size();
            rows.add(OddsBox.setRow(i, i == activeSet, n, red, pct(c.perSet()[i])));
            for (Map.Entry<String, Double> e : sets.get(i).entrySet()) {
                OrbLine.Row r = byKey.get(e.getKey());
                if (r == null) continue;
                boolean isRed = must.get(i).contains(e.getKey());
                rows.add(new String[] {
                    OddsBox.targetLabel(isRed, OddsBox.isEither(n, red, isRed), r.label()),
                    "§7≥ " + r.spread().format(OrbOdds.needValue(r.spread(), e.getValue(), min)) + " §8("
                            + Math.round(e.getValue() * 100) + "%)"
                });
            }
            if (affixes) affixRows(rows, rules, i, byKey, min, br);
            expect(rows, c.perSet()[i]);
            if (imprint && type == OrbType.DIVINITY && i == activeSet)
                rows.addAll(ImprintFirst.oddsRows(item.rows(), sets.get(i), must.get(i), c.perSet()[i], min));
            if (type == OrbType.DIVINITY && i == activeSet) {
                List<String> steps = DivinitySteps.of(
                        item.rows(),
                        sets.get(i),
                        must.get(i),
                        c.perSet()[i],
                        min,
                        imprint,
                        affixes ? DivinityAffixes.needs(rules, i, br) : List.of(),
                        br);
                if (!steps.isEmpty()) {
                    rows.add(OddsBox.section("STEPS", ""));
                    for (int k = 0; k < steps.size(); k++)
                        rows.add(new String[] {"§f" + (k + 1) + ". §7" + steps.get(k), null});
                }
            }
        }
        if (used == 0) rows.add(new String[] {"§8pick target % in the panel", null});
        if (used > 1) {
            rows.add(OddsBox.anySetRow(pct(c.met())));
            expect(rows, c.met());
        }
        if (!c.exact()) rows.add(new String[] {"§8≈ simulated estimate (many combinations)", null});
        return rows;
    }

    /** A set whose rows were all skipped has nothing left for the orb to roll: it is met with certainty. */
    private static OrbOdds.Chance withSkippedSets(OrbOdds.Chance c, OrbRules rules, ImprintFirst.Adjusted adj) {
        List<Map<String, Double>> sets = adj.sets();
        double[] per = c.perSet().clone();
        double met = c.met();
        for (int i = 0; i < OrbRules.SETS; i++)
            if (rules.hasTargets(i) && sets.get(i).isEmpty() && !adj.dead()[i]) {
                per[i] = 1;
                met = 1;
            }
        return new OrbOdds.Chance(met, per, c.exact());
    }

    /** The affix lines of set {@code i}: each converted line with the expected uses of its affix. */
    private static void affixRows(
            List<String[]> rows, OrbRules rules, int i, Map<String, OrbLine.Row> byKey, double min, BonusRules br) {
        for (DivinityAffixes.Need n : DivinityAffixes.needs(rules, i, br)) {
            OrbLine.Row r = byKey.get(n.rowKey());
            if (r == null) continue;
            double uses = DivinityAffixes.uses(n, r.spread(), min, br);
            rows.add(new String[] {
                "§d  " + DivinityAffixes.label(n.affix()) + " §8" + r.label() + " ≥ " + n.pct() + "%",
                Double.isInfinite(uses)
                        ? "§cnever"
                        : "§f≈ " + String.format(java.util.Locale.ROOT, "%.1f", uses) + " uses"
            });
        }
    }

    /** Average orbs (1/P) and the orbs for a 90 % chance. */
    private static void expect(List<String[]> rows, double p) {
        OddsBox.expect(rows, p, 0, "orbs", OrbOdds.orbsFor(p, 0.9));
    }
}
