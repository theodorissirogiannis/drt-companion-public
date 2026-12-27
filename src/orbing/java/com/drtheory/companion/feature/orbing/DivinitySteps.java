package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.orbing.BonusRules;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The steps a Divinity run takes for the active set, in the order the run does them (pure). The orbs come first and skip
 * the rows an affix converts; with the Imprint switch on and a hardest line the run imprints that line as soon as an orb
 * rolls it at its target and goes on for the others; the affix step runs last, once the orbs met the set.
 */
public final class DivinitySteps {

    private DivinitySteps() {}

    /**
     * The step texts (no numbers). {@code pSet} is the chance per orb of the set's open rows; {@code needs} the affix needs
     * of the set (empty with Use affixes off). Empty when the set needs neither orbs nor affixes.
     */
    public static List<String> of(
            List<OrbLine.Row> rows,
            Map<String, Double> targets,
            Set<String> must,
            double pSet,
            double min,
            boolean imprint,
            List<DivinityAffixes.Need> needs,
            BonusRules br) {
        Map<String, OrbLine.Row> byKey = new LinkedHashMap<>();
        for (OrbLine.Row r : rows) byKey.put(r.rowKey(), r);
        List<String> out = new ArrayList<>();
        boolean orbs = pSet < 1 - 1e-9 && !targets.isEmpty();
        ImprintFirst.Pick pick = imprint && orbs ? ImprintFirst.hardest(rows, targets, min) : null;
        if (pick != null) {
            double first = 1 / pick.p();
            double rest = ImprintFirst.orbsImprintFirst(pick, targets, must, rows, min) - first;
            out.add("Orb of Divinity until " + pick.label() + " ≥ " + percent(pick.target()) + orbs(first));
            out.add("Imprint " + pick.label() + " at the Enchanter");
            if (rest > 0) out.add("Orb of Divinity until the other targets are met" + orbs(rest));
        } else if (orbs) {
            List<String> labels = new ArrayList<>();
            for (String k : targets.keySet())
                if (byKey.containsKey(k)) labels.add(byKey.get(k).label());
            out.add("Orb of Divinity until " + (labels.isEmpty() ? "the set" : String.join(", ", labels)) + " is met"
                    + orbs(pSet > 0 ? 1 / pSet : Double.POSITIVE_INFINITY));
        }
        for (DivinityAffixes.Need n : needs) {
            OrbLine.Row r = byKey.get(n.rowKey());
            if (r == null) continue;
            double uses = DivinityAffixes.uses(n, r.spread(), min, br);
            out.add("Affix: " + DivinityAffixes.label(n.affix()) + " until " + r.label() + " ≥ " + n.pct() + "%"
                    + (Double.isInfinite(uses) ? " (never)" : String.format(Locale.ROOT, " (~%.1f uses)", uses)));
        }
        return out;
    }

    private static String percent(double fraction) {
        return Math.round(Math.min(1, fraction) * 100) + "%";
    }

    private static String orbs(double n) {
        return Double.isInfinite(n)
                ? " (never)"
                : String.format(Locale.ROOT, " (~%,d orbs)", Math.max(1, Math.round(n)));
    }
}
