package com.drtheory.companion.core.domain.orbing;

import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Runs a plan many times on concrete items for the estimate box: expected orbs, imprint clicks and gems, the chance of
 * finishing within a budget, and the end step's affix uses. With held orb counts it also gives the chance of finishing
 * with what the player holds, either following the cheapest plan and stopping at the first missing orb (Cheapest mode
 * pauses there) or taking the best action still in stock ({@link #bestChance}, the "Best chance with my orbs" mode).
 */
public final class PlanSim {

    public static final int DEFAULT_RUNS = 2000;
    public static final long SEED = 0x5EED_0B5L;

    private static final int MAX_STEPS = 20_000;
    /** Imprint clicks in a row after which a run counts as stuck and unfinished. */
    private static final int MAX_IMPRINT_STREAK = 50;

    private static final int ITEM_SAMPLES = 200;
    private static final PlanAction[] ACTION = PlanAction.values();
    private static final double[] MULTIPLIERS = {0.25, 0.5, 2, 4, 8};
    private static final double SAME = 0.002;

    /**
     * What a plan did over {@code runs} runs: the share that reached the goal, the mean gems and actions per run (failed runs
     * included), the sorted gem totals of the runs that finished, and the end step's mean affix uses and the share of
     * finished items whose element was the wrong one.
     */
    public record Estimate(
            int runs,
            double success,
            double meanGems,
            double[] meanCount,
            double[] finishedGems,
            double[] meanAffixUses,
            double wrongElement) {

        /** The mean number of times {@code a} was used. */
        public double count(PlanAction a) {
            return meanCount[a.ordinal()];
        }

        /** The mean uses of an end-step affix. */
        public double affixUses(PlanEndStep.Affix a) {
            return meanAffixUses[a.ordinal()];
        }

        /** The chance of reaching the goal while spending at most {@code gems}. */
        public double chanceWithin(double gems) {
            int i = 0;
            while (i < finishedGems.length && finishedGems[i] <= gems) i++;
            return runs == 0 ? 0 : i / (double) runs;
        }

        /** The gems that reach the goal with chance {@code chance} (0..1); NaN when the runs never get there. */
        public double gemsFor(double chance) {
            int need = (int) Math.ceil(chance * runs);
            if (need <= 0) return 0;
            return need > finishedGems.length ? Double.NaN : finishedGems[need - 1];
        }
    }

    /** The chance mode's plan: the policy picked by the shadow-price search and its estimate. */
    public record Choice(PlanSolver.Policy policy, Estimate estimate) {}

    /**
     * Runs {@code p} from {@code start}. {@code gems} prices each action (by ordinal) for the totals. {@code held} (by
     * ordinal; imprint clicks are bought at the Enchanter and never run out) limits the orbs, null for no limit. With
     * {@code fallback} a missing orb is replaced by the best orb action still in stock (never by imprint, unless imprint is the policy's own best); without, the run stops there and counts
     * as not finished.
     */
    public static Estimate run(
            PlanSolver.Policy p,
            double[] gems,
            PlanModel.Item start,
            int[] held,
            boolean fallback,
            int runs,
            long seed) {
        PlanModel m = p.model();
        SplittableRandom r = new SplittableRandom(seed);
        double[] count = new double[ACTION.length];
        double[] uses = new double[PlanEndStep.Affix.values().length];
        double[] finished = new double[runs];
        int done = 0, wrong = 0;
        double spentAll = 0;
        for (int run = 0; run < runs; run++) {
            PlanModel.Item it = start.copy();
            int[] stock = held == null ? null : held.clone();
            double spent = 0;
            boolean ok = false;
            int streak = 0;
            for (int step = 0; step < MAX_STEPS; step++) {
                if (m.done(it)) {
                    ok = true;
                    break;
                }
                PlanAction a = choose(p, it, stock, fallback, r);
                if (a == null) break;
                streak = a == PlanAction.IMPRINT ? streak + 1 : 0;
                if (streak > MAX_IMPRINT_STREAK) break;
                m.apply(a, it, r);
                spent += gems[a.ordinal()];
                count[a.ordinal()]++;
                if (stock != null && a != PlanAction.IMPRINT) stock[a.ordinal()]--;
            }
            spentAll += spent;
            if (!ok) continue;
            finished[done++] = spent;
            double[] u = PlanEndStep.uses(m, it);
            for (int i = 0; i < u.length; i++) uses[i] += u[i];
            if (u[PlanEndStep.Affix.PRISMATIC.ordinal()] > 0) wrong++;
        }
        for (int i = 0; i < count.length; i++) count[i] /= runs;
        for (int i = 0; i < uses.length; i++) uses[i] = done == 0 ? 0 : uses[i] / done;
        double[] sorted = Arrays.copyOf(finished, done);
        Arrays.sort(sorted);
        return new Estimate(
                runs,
                done / (double) runs,
                spentAll / runs,
                count,
                sorted,
                uses,
                done == 0 ? 0 : wrong / (double) done);
    }

    private static PlanAction choose(
            PlanSolver.Policy p, PlanModel.Item it, int[] stock, boolean fallback, SplittableRandom r) {
        PlanModel m = p.model();
        int s = m.find(it);
        List<PlanAction> ranked;
        if (s >= 0) ranked = p.ranked(s);
        else {
            double[] q = p.q(it, r, ITEM_SAMPLES);
            ranked = new java.util.ArrayList<>();
            for (PlanAction a : ACTION) if (Double.isFinite(q[a.ordinal()])) ranked.add(a);
            ranked.sort(java.util.Comparator.comparingDouble(a -> q[a.ordinal()]));
        }
        boolean skipped = false;
        for (PlanAction a : ranked) {
            if (!m.usable(a, it)) continue;
            boolean inStock = stock == null || a == PlanAction.IMPRINT || stock[a.ordinal()] > 0;
            // Imprint is bought with gems and never runs out: as a fallback for a missing orb it would be clicked
            // forever, so it is only taken when it is the policy's own best action here.
            if (inStock && !(skipped && a == PlanAction.IMPRINT)) return a;
            if (!fallback) return null;
            skipped = true;
        }
        return null;
    }

    /**
     * The "Best chance with my orbs" plan: the highest chance of reaching the goal with the held orbs, never buying more.
     * It searches shadow prices (an orb the player holds few of becomes dearer, so the plan saves it for the states where it
     * matters most) and keeps the policy with the best simulated chance; ties go to the fewer gems.
     */
    public static Choice bestChance(
            PlanModel m, double[] gems, PlanModel.Item start, int[] held, int searchRuns, int runs, long seed) {
        double[] base = gems.clone();
        for (PlanAction a : ACTION)
            if (a != PlanAction.IMPRINT && held[a.ordinal()] <= 0) base[a.ordinal()] = Double.NaN;
        PlanSolver.Policy best = PlanSolver.solve(m, base);
        Estimate bestEst = run(best, gems, start, held, true, searchRuns, seed);
        for (int round = 0; round < 3; round++) {
            boolean improved = false;
            for (PlanAction a : ACTION) {
                if (a == PlanAction.IMPRINT || Double.isNaN(best.cost(a))) continue;
                for (double mult : MULTIPLIERS) {
                    double[] c = new double[ACTION.length];
                    for (PlanAction b : ACTION) c[b.ordinal()] = best.cost(b);
                    c[a.ordinal()] *= mult;
                    PlanSolver.Policy p = PlanSolver.solve(m, c);
                    Estimate e = run(p, gems, start, held, true, searchRuns, seed);
                    boolean better = e.success() > bestEst.success() + SAME
                            || (Math.abs(e.success() - bestEst.success()) <= SAME
                                    && e.meanGems() < bestEst.meanGems() - 1e-9);
                    if (better) {
                        best = p;
                        bestEst = e;
                        improved = true;
                    }
                }
            }
            if (!improved) break;
        }
        return new Choice(best, run(best, gems, start, held, true, runs, seed + 1));
    }

    private PlanSim() {}
}
