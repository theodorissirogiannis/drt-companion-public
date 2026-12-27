package com.drtheory.companion.core.domain.orbing;

import java.util.ArrayList;
import java.util.List;

/**
 * The end step, after orbing reached every wanted line at family level and the imprint was removed (free at the Enchanter):
 * affixes turn the wrong members into the wanted ones. Prismatic / Polaric / Unwavering / Alluring turn an element / vs. /
 * defence / find into a random other member of its family (an element needs 5 uses on average, the others 2); Proficient
 * turns a random other attribute into its class attribute, a short random walk solved exactly here.
 */
public final class PlanEndStep {

    /** The end-step affixes, with the family each converts (null: Proficient, the attributes). */
    public enum Affix {
        PRISMATIC("Prismatic Alteration", "element"),
        POLARIC("Polaric Alteration", "vs"),
        UNWAVERING("Unwavering Alteration", "defence"),
        ALLURING("Alluring Alteration", "find"),
        PROFICIENT("Proficient Alteration", null);

        public final String label;
        public final String family;

        Affix(String label, String family) {
            this.label = label;
            this.family = family;
        }

        static Affix of(String family) {
            for (Affix a : values()) if (family.equals(a.family)) return a;
            return null;
        }
    }

    /** The expected uses of each affix (by ordinal) to finish an item whose wanted lines are all hit at family level. */
    public static double[] uses(PlanModel m, PlanModel.Item it) {
        double[] out = new double[Affix.values().length];
        BonusRules rules = m.rules();
        List<String> have = m.names(it);
        List<String> wantAttr = new ArrayList<>();
        for (String w : m.goal().wanted()) {
            String fam = rules.affixFamily(w);
            if (rules.attribute(w)) {
                wantAttr.add(w);
                continue;
            }
            if (fam == null || m.goal().exact().contains(w) || have.contains(w)) continue;
            Affix a = Affix.of(fam);
            boolean member = false;
            for (String h : have) member |= fam.equals(rules.family(h));
            if (a != null && member) out[a.ordinal()] += rules.members(fam).size() - 1;
        }
        if (!wantAttr.isEmpty()) {
            List<String> attrs = new ArrayList<>(rules.attributes());
            int s = 0, w = 0;
            for (String h : have) if (attrs.contains(h)) s |= 1 << attrs.indexOf(h);
            for (String x : wantAttr) w |= 1 << attrs.indexOf(x);
            out[Affix.PROFICIENT.ordinal()] += proficient(s, w, attrs.size());
        }
        return out;
    }

    /**
     * Expected Proficient uses from attribute set {@code have} to one containing {@code want} (bit masks over {@code n}
     * attributes), using the best class each time: a Proficient for a missing attribute X turns one of the item's
     * attributes, picked at random, into X. NaN when the item has fewer attributes than wanted.
     */
    static double proficient(int have, int want, int n) {
        if ((have & want) == want) return 0;
        int size = Integer.bitCount(have);
        if (size < Integer.bitCount(want)) return Double.NaN;
        return table(size, want, n)[have];
    }

    /** The expected uses to reach {@code want} from each attribute set of {@code size} attributes (the others stay 0). */
    private static double[] table(int size, int want, int n) {
        double[] e = new double[1 << n];
        for (int sweep = 0; sweep < 10_000; sweep++) {
            double delta = 0;
            for (int s = 0; s < 1 << n; s++) {
                if (Integer.bitCount(s) != size || (s & want) == want) continue;
                double best = Double.MAX_VALUE;
                for (int x = 0; x < n; x++) {
                    if ((s & (1 << x)) != 0) continue;
                    double sum = 0;
                    for (int y = 0; y < n; y++) if ((s & (1 << y)) != 0) sum += e[(s & ~(1 << y)) | (1 << x)];
                    best = Math.min(best, 1 + sum / size);
                }
                delta = Math.max(delta, Math.abs(best - e[s]));
                e[s] = best;
            }
            if (delta < 1e-12) break;
        }
        return e;
    }

    /**
     * The attribute whose class affix to use next from attribute set {@code have} towards {@code want} (bit masks over
     * {@code n} attributes): the missing wanted attribute with the lowest expected remaining uses; -1 when nothing is missing
     * or the item has fewer attributes than wanted.
     */
    public static int bestAttribute(int have, int want, int n) {
        if ((have & want) == want || Integer.bitCount(have) < Integer.bitCount(want)) return -1;
        int size = Integer.bitCount(have);
        double[] e = table(size, want, n);
        int bestX = -1;
        double bestV = Double.MAX_VALUE;
        for (int x = 0; x < n; x++) {
            if ((want & (1 << x)) == 0 || (have & (1 << x)) != 0) continue;
            double sum = 0;
            for (int y = 0; y < n; y++) if ((have & (1 << y)) != 0) sum += e[(have & ~(1 << y)) | (1 << x)];
            double v = 1 + sum / size;
            if (v < bestV - 1e-9) {
                bestV = v;
                bestX = x;
            }
        }
        return bestX;
    }

    private PlanEndStep() {}
}
