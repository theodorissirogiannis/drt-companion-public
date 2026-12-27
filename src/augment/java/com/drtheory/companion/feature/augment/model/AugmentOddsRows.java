package com.drtheory.companion.feature.augment.model;

import static com.drtheory.companion.ui.PanelDraw.pct;

import com.drtheory.companion.core.domain.StatNames;
import com.drtheory.companion.core.domain.augment.AugmentOdds;
import com.drtheory.companion.ui.OddsBox;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The rows of the Augment odds box (pure): the roll's odds and, for the item in the smith, each rule set's chance. */
public final class AugmentOddsRows {

    private AugmentOddsRows() {}

    /**
     * The odds box's rows for an item with these bonus stats ({left, right}; right null = heading / text). Same rows at
     * the smith and in the Augments tab. {@code cost} is what one reroll costs.
     */
    public static List<String[]> rows(AugmentRules rules, long cost, List<String> stats, boolean myth) {
        AugmentOdds o = AugmentOdds.DR;
        List<String[]> rows = new ArrayList<>(); // {left, right}; right null = heading / text
        rows.add(OddsBox.section("RARITY PER AUGMENT", null));
        if (myth) rows.add(new String[] {AugmentRarity.code(6) + "Mythic §8(mythic items)", "§f100%"});
        else
            for (int r = 1; r <= 5; r++)
                rows.add(new String[] {AugmentRarity.code(r) + AugmentRarity.name(r), "§f" + pct(o.rarity[r])});
        rows.add(OddsBox.section("AUGMENTS PER ROLL", null));
        double[] q = stats.isEmpty() ? o.count : o.countFor(stats.size());
        for (int k = 1; k <= AugmentOdds.MAX_AUGMENTS; k++)
            if (q[k] > 0) rows.add(new String[] {"§f" + k + (k == 1 ? " augment" : " augments"), "§f" + pct(q[k])});
        if (!stats.isEmpty()) {
            List<Map<String, Integer>> sets = rules.allTargetSets();
            List<Set<String>> must = rules.allMustSets();
            rows.add(OddsBox.section("YOUR SETS", "on " + stats.size() + " attributes"));
            int used = 0;
            for (int i = 0; i < AugmentRules.SETS; i++) {
                Map<String, Integer> targets = rules.targets(i);
                Set<String> red = rules.must(i);
                if (targets.isEmpty()) continue;
                used++;
                AugmentOdds.Chance c = o.chance(stats, List.of(targets), List.of(red), myth);
                int n = targets.size(), m = 0;
                for (String k : targets.keySet()) if (red.contains(k)) m++;
                rows.add(OddsBox.setRow(i, i == rules.active(), n, m, pct(c.met)));
                for (Map.Entry<String, Integer> e : targets.entrySet()) {
                    int r = AugmentRarity.clamp(e.getValue());
                    boolean isRed = red.contains(e.getKey()), either = OddsBox.isEither(n, m, isRed);
                    rows.add(new String[] {
                        OddsBox.targetLabel(isRed, either, StatNames.label(e.getKey())),
                        AugmentRarity.code(r) + AugmentRarity.name(r) + (r < (myth ? 6 : 5) ? "+" : "") + " §8"
                                + pct(o.atLeast(r, myth))
                    });
                }
                String lands = m == 0
                        ? (n == 1 ? "Gets augmented" : "One gets augmented")
                        : m < n
                                ? (m == 1 ? "Red" : "All " + m + " red") + " + another augmented"
                                : m == 1 ? "Gets augmented" : "All " + m + " augmented";
                rows.add(new String[] {"§7  " + lands, "§7" + pct(c.placed)});
                rows.add(new String[] {
                    "§7  Rarity " + (m > 1 || (m > 0 && m < n) ? "rolls hit" : "roll hits"), "§7" + pct(c.rarities())
                });
                expect(rows, c.met, cost);
            }
            if (used == 0) rows.add(new String[] {"§8pick target rarities in the panel", null});
            if (used > 1) {
                AugmentOdds.Chance c = o.chance(stats, sets, must, myth);
                rows.add(OddsBox.anySetRow(pct(c.met)));
                expect(rows, c.met, cost);
            }
        }
        return rows;
    }

    /**
     * {@code rows} cut to at most {@code max} rows: when they are too many, the generic sections before "YOUR SETS" go first (the item's
     * own chances are what the panel is for), then the tail is cut and ends in a pointer to the Augments tab's odds page.
     */
    public static List<String[]> fit(List<String[]> rows, int max) {
        if (rows.size() <= max) return rows;
        int mine = -1;
        for (int i = 0; i < rows.size(); i++)
            if (rows.get(i)[0].contains("YOUR SETS")) {
                mine = i;
                break;
            }
        List<String[]> out = new ArrayList<>(mine > 0 ? rows.subList(mine, rows.size()) : rows);
        if (out.size() <= max) return out;
        if (max <= 0) return List.of();
        out = new ArrayList<>(out.subList(0, max - 1));
        out.add(new String[] {"§8more: Augments tab, Odds", null});
        return out;
    }

    /** Average rolls (1/P) and rolls for a 90 % chance, each with its gems. */
    private static void expect(List<String[]> rows, double p, long cost) {
        OddsBox.expect(rows, p, cost, "rolls", AugmentOdds.rollsFor(p, 0.9));
    }
}
