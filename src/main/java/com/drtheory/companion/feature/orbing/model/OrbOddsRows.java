package com.drtheory.companion.feature.orbing.model;

import static com.drtheory.companion.ui.PanelDraw.pct;

import com.drtheory.companion.feature.orbing.OrbItem;
import com.drtheory.companion.feature.orbing.OrbLine;
import com.drtheory.companion.feature.orbing.OrbOdds;
import com.drtheory.companion.feature.orbing.OrbRules;
import com.drtheory.companion.feature.orbing.OrbSpread;
import com.drtheory.companion.feature.orbing.OrbType;
import com.drtheory.companion.ui.OddsBox;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The Orbing odds box (pure): its rows for the marked item, and the chance per orb kept until its inputs change. */
public final class OrbOddsRows {

    private String oddsKey = "";
    private OrbOdds.Chance oddsChance;

    /** The chance per orb for the rule sets, cached until they, the minimum or the item's ranges change. */
    public OrbOdds.Chance chanceFor(
            double min, List<Map<String, Double>> sets, List<Set<String>> must, Map<String, OrbSpread> spreads) {
        String key = min + "|" + sets + "|" + must + "|" + spreads;
        if (!key.equals(oddsKey)) {
            oddsKey = key;
            oddsChance = OrbOdds.chance(min, sets, must, spreads);
        }
        return oddsChance;
    }

    /** The odds box's rows ({left, right}; right null = heading / text) for the marked item under the current rule sets; {@code min} is the enchanter's minimum as a fraction and {@code minPct} as a percentage. */
    public List<String[]> rows(OrbItem item, OrbRules rules, int activeSet, OrbType type, double min, int minPct) {
        List<String[]> rows = new ArrayList<>();
        rows.add(OddsBox.section("ROLL PER ORB", type.label));
        rows.add(new String[] {"§7Enchanter minimum", minPct == 0 ? "§f0% §8(none)" : "§f" + minPct + "%"});
        if (item.rows().isEmpty()) {
            rows.add(new String[] {"§8mark an item with " + type.label + " lines", null});
            return rows;
        }
        Map<String, OrbLine.Row> byKey = new LinkedHashMap<>();
        for (OrbLine.Row r : item.rows()) byKey.put(r.rowKey(), r);
        List<Map<String, Double>> sets = rules.fractionSets();
        List<Set<String>> must = rules.effectiveMust();
        Map<String, OrbSpread> spreads = item.spreads();
        // Each targeted row once, at the easiest target any set gives it: the value it needs and how many values reach
        // it.
        for (Map.Entry<String, Integer> e : rules.merged().entrySet()) {
            OrbLine.Row r = byKey.get(e.getKey());
            if (r == null) continue;
            double t = e.getValue() / 100.0;
            OrbSpread sp = r.spread();
            rows.add(new String[] {
                "§f" + r.label() + " §7≥ " + sp.format(OrbOdds.needValue(sp, t, min)) + " §8(" + e.getValue() + "%)",
                "§f" + pct(OrbOdds.atLeast(sp, t, min))
            });
            rows.add(new String[] {
                "§7  " + OrbOdds.hits(sp, t, min) + " of " + OrbOdds.possible(sp, min) + " values", null
            });
        }
        rows.add(OddsBox.section("YOUR SETS", "on " + item.lines().size() + " lines"));
        int met = rules.metSet(item.rolls());
        if (met >= 0) rows.add(new String[] {"§aTargets already met", "Set " + (met + 1)});
        OrbOdds.Chance c = chanceFor(min, sets, must, spreads);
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
            expect(rows, c.perSet()[i]);
        }
        if (used == 0) rows.add(new String[] {"§8pick target % in the panel", null});
        if (used > 1) {
            rows.add(OddsBox.anySetRow(pct(c.met())));
            expect(rows, c.met());
        }
        if (!c.exact()) rows.add(new String[] {"§8≈ simulated estimate (many combinations)", null});
        return rows;
    }

    /** Average orbs (1/P) and the orbs for a 90 % chance. */
    private static void expect(List<String[]> rows, double p) {
        OddsBox.expect(rows, p, 0, "orbs", OrbOdds.orbsFor(p, 0.9));
    }
}
