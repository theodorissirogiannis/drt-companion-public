package com.drtheory.companion.feature.orbing;

import com.drtheory.companion.core.domain.StatNames;
import com.drtheory.companion.core.domain.orbing.BonusRules;
import com.drtheory.companion.core.domain.orbing.PlanAction;
import com.drtheory.companion.core.domain.orbing.PlanEndStep;
import com.drtheory.companion.core.domain.orbing.PlanModel;
import com.drtheory.companion.core.domain.orbing.PlanSolver;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;

/** What the planner run does next on an item (pure, like {@link OrbRun}): act, pause for an orb or the imprint, or stop. */
final class PlanDecision {

    enum Kind {
        /** Apply {@code action} with its orb. */
        ACT,
        /** The best action's orb is missing: wait for it ({@code alternative}: the best action available now). */
        SHORT,
        /** The plan says imprint: wait at the Enchanter until the item shows an imprint. */
        IMPRINT,
        /** Every wanted line is hit at family level: the end step. */
        DONE,
        /** No action helps. */
        STUCK
    }

    /** {@code action} and {@code alternative} are null when they do not apply; {@code text} is the panel line. */
    record Step(Kind kind, PlanAction action, PlanAction alternative, String text) {}

    static final int SAMPLES = 300;

    /**
     * The next step on {@code item}. {@code held} counts the orbs and Greater Nullifications by action ordinal. Cheapest mode
     * stops with "Short on X (Tn)" when the best orb is missing; best-chance mode takes the best action in stock instead.
     */
    static Step decide(
            PlanSolver.Policy policy,
            PlanModel.Item item,
            int[] held,
            int tier,
            boolean chanceMode,
            SplittableRandom rng) {
        return decide(policy, item, held, tier, chanceMode, rng, null);
    }

    /** The share by which the orb already on the cursor may cost more than the best one and still be kept. */
    static final double KEEP_CURSOR = 0.02;

    /** A deterministic seed for the Monte-Carlo q estimate of an item state, so one state always gives one answer. */
    static long seed(List<String> lines, String imprinted) {
        return (String.join(",", lines) + "|" + imprinted).hashCode() * 31L + 7;
    }

    /** As above; {@code cursor} is the orb the cursor holds (null for none): it is kept when it is within sampling noise of the best. */
    static Step decide(
            PlanSolver.Policy policy,
            PlanModel.Item item,
            int[] held,
            int tier,
            boolean chanceMode,
            SplittableRandom rng,
            PlanAction cursor) {
        PlanModel m = policy.model();
        if (m.done(item)) return new Step(Kind.DONE, null, null, "Wanted lines hit: the affixes come next");
        double[] q = policy.q(item, rng, SAMPLES);
        List<PlanAction> ranked = new ArrayList<>();
        for (PlanAction a : PlanAction.values()) if (Double.isFinite(q[a.ordinal()])) ranked.add(a);
        ranked.sort(Comparator.comparingDouble(a -> q[a.ordinal()]));
        if (ranked.isEmpty()) return new Step(Kind.STUCK, null, null, "No orb gets this item closer to the goal");
        PlanAction best = ranked.get(0);
        if (cursor != null
                && cursor != best
                && best != PlanAction.IMPRINT
                && ranked.contains(cursor)
                && inStock(cursor, held)
                && q[cursor.ordinal()] <= q[best.ordinal()] * (1 + KEEP_CURSOR)) best = cursor;
        if (best == PlanAction.IMPRINT) return imprint(policy, item);
        if (inStock(best, held)) return new Step(Kind.ACT, best, null, "Next: " + best.label);
        PlanAction alt = null;
        for (PlanAction a : ranked)
            if (a != best && inStock(a, held)) {
                alt = a;
                break;
            }
        if (chanceMode) {
            if (alt == null) return new Step(Kind.SHORT, best, null, "Out of orbs (T" + tier + ")");
            return alt == PlanAction.IMPRINT
                    ? imprint(policy, item)
                    : new Step(Kind.ACT, alt, null, "Next: " + alt.label);
        }
        String text = "Short on " + best.label + " (T" + tier + ")";
        if (alt != null) text += ". Best now: " + alt.label;
        return new Step(Kind.SHORT, best, alt, text);
    }

    private static boolean inStock(PlanAction a, int[] held) {
        return a == PlanAction.IMPRINT || held[a.ordinal()] > 0;
    }

    private static Step imprint(PlanSolver.Policy policy, PlanModel.Item item) {
        String line = imprintTarget(policy, item);
        return new Step(
                Kind.IMPRINT,
                PlanAction.IMPRINT,
                null,
                "Imprint at the Enchanter: aim for " + (line == null ? "any line" : StatNames.label("dr:" + line)));
    }

    /** The line whose imprint leaves the plan cheapest (a wanted one to keep, or the other one to remove); null for none. */
    static String imprintTarget(PlanSolver.Policy policy, PlanModel.Item item) {
        PlanModel m = policy.model();
        List<String> names = m.names(item);
        String best = null;
        double bestV = Double.POSITIVE_INFINITY;
        for (String n : names) {
            int s = m.find(m.item(names, n));
            double v = s < 0 ? Double.POSITIVE_INFINITY : policy.value(s);
            if (best == null || v < bestV) {
                best = n;
                bestV = v;
            }
        }
        return best;
    }

    /** The end-step line for a goal-reached item: remove the imprint first, then the affixes. */
    static String endStep(boolean imprinted) {
        return imprinted ? "Remove the imprint at the Enchanter (free)" : "Affixes: see below";
    }

    /** The end-step affixes' {@code dr:affix_type} with their names, in the order the planner shows them. */
    static final Map<String, String> AFFIX_LABELS = new LinkedHashMap<>();

    static {
        AFFIX_LABELS.put("POLARIC_ALTERATION", "Polaric Alteration");
        AFFIX_LABELS.put("UNWAVERING_ALTERATION", "Unwavering Alteration");
        AFFIX_LABELS.put("ALLURING_ALTERATION", "Alluring Alteration");
        AFFIX_LABELS.put("PRISMATIC_ALTERATION", "Prismatic Alteration");
        AFFIX_LABELS.put("WARRIOR_ALTERATION", "Warrior Alteration");
        AFFIX_LABELS.put("ROGUE_ALTERATION", "Rogue Alteration");
        AFFIX_LABELS.put("REAVER_ALTERATION", "Reaver Alteration");
        AFFIX_LABELS.put("PALADIN_ALTERATION", "Paladin Alteration");
    }

    private static final Map<String, String> FAMILY_AFFIX = Map.of(
            "vs", "POLARIC_ALTERATION",
            "defence", "UNWAVERING_ALTERATION",
            "find", "ALLURING_ALTERATION",
            "element", "PRISMATIC_ALTERATION");

    private static final Map<String, String> CLASS_AFFIX = Map.of(
            "strength", "WARRIOR_ALTERATION",
            "dexterity", "ROGUE_ALTERATION",
            "intellect", "REAVER_ALTERATION",
            "vitality", "PALADIN_ALTERATION");

    /** The class affix that turns another attribute into {@code stat} (strength, dexterity, intellect, vitality), null for none. */
    static String classAffix(String stat) {
        return CLASS_AFFIX.get(stat);
    }

    /** The family affix that converts a member of {@code family}, null for none. */
    static String familyAffix(String family) {
        return family == null ? null : FAMILY_AFFIX.get(family);
    }

    enum EndKind {
        /** Apply {@code affix}. */
        APPLY,
        /** The affix is not in the inventory: wait for it. */
        SHORT,
        /** The item is imprinted: remove the imprint at the Enchanter first. */
        IMPRINT,
        /** Every wanted line is on the item. */
        DONE,
        /** No affix can finish this item. */
        STUCK
    }

    /** {@code affix} is the {@code dr:affix_type} to apply or wait for (null otherwise); {@code text} is the panel line. */
    record EndStep(EndKind kind, String affix, String text) {}

    /**
     * The next end-step action on an item whose wanted lines are hit at family level: remove the imprint, then convert each
     * wanted line the item lacks with its family's affix (a wanted attribute with the class affix of the cheapest remaining
     * attribute; a wrong element with Prismatic like any other family). {@code held} counts the affixes of the item's tier
     * by {@code dr:affix_type}.
     */
    static EndStep endStep(
            BonusRules rules,
            List<String> wanted,
            Set<String> exact,
            List<String> lines,
            String imprinted,
            Map<String, Integer> held,
            int tier) {
        List<String> missing = new ArrayList<>();
        for (String w : wanted) if (!lines.contains(w)) missing.add(w);
        if (missing.isEmpty()) return new EndStep(EndKind.DONE, null, "Wanted lines on the item");
        if (imprinted != null) return new EndStep(EndKind.IMPRINT, null, endStep(true));
        String affix = null;
        for (String w : missing) {
            String fam = rules.family(w);
            if (fam == null || exact.contains(w)) continue;
            boolean member = false;
            for (String l : lines) member |= fam.equals(rules.family(l));
            if (!member) return new EndStep(EndKind.STUCK, null, "No " + fam + " line to convert into " + label(w));
            affix = FAMILY_AFFIX.get(fam);
            break;
        }
        if (affix == null) {
            List<String> attrs = new ArrayList<>(rules.attributes());
            int have = 0, want = 0;
            for (String l : lines) if (attrs.contains(l)) have |= 1 << attrs.indexOf(l);
            for (String w : missing) if (attrs.contains(w)) want |= 1 << attrs.indexOf(w);
            for (String w : wanted) if (attrs.contains(w)) want |= 1 << attrs.indexOf(w);
            int x = PlanEndStep.bestAttribute(have, want, attrs.size());
            if (x < 0) return new EndStep(EndKind.STUCK, null, "No attribute line to convert");
            affix = CLASS_AFFIX.get(attrs.get(x));
        }
        String name = AFFIX_LABELS.getOrDefault(affix, affix);
        if (held.getOrDefault(affix, 0) <= 0)
            return new EndStep(EndKind.SHORT, affix, "Short on " + name + " (T" + tier + ")");
        return new EndStep(EndKind.APPLY, affix, "Next: " + name);
    }

    private static String label(String type) {
        return StatNames.label("dr:" + type);
    }

    /**
     * An orb of the planner is settled once the cursor shows the orb stack again (or is empty after the last orb) and the
     * item changed; a reroll that gave the same lines is taken as done after {@link #SAME_AFTER_MS}.
     */
    static boolean settled(boolean itemChanged, boolean cursorBack, long sinceClickMs) {
        return cursorBack && (itemChanged || sinceClickMs >= SAME_AFTER_MS);
    }

    static final long SAME_AFTER_MS = 700;

    private PlanDecision() {}
}
