package com.drtheory.companion.core.domain.orbing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.SplittableRandom;

/**
 * The cheapest way to the goal: value iteration over a {@link PlanModel}'s states, each action costing its price (gems, or
 * a shadow price in inventory mode). Imprint and Greater Nullification are actions like the others, picked only where they
 * lower the expected cost, so a plan with imprint allowed never costs more than one without.
 */
public final class PlanSolver {

    /** A state the goal can't be reached from (or not with the allowed actions). */
    public static final double UNREACHABLE = Double.POSITIVE_INFINITY;

    private static final int MAX_SWEEPS = 200_000;
    private static final double TOLERANCE = 1e-10;
    private static final double HUGE = 1e15;
    private static final PlanAction[] ACTION = PlanAction.values();

    /** The solved plan: the expected cost to the goal from every state and the action values. */
    public static final class Policy {
        private final PlanModel model;
        private final double[] cost;
        private final double[] value;
        private final double[][] q;

        Policy(PlanModel model, double[] cost, double[] value, double[][] q) {
            this.model = model;
            this.cost = cost;
            this.value = value;
            this.q = q;
        }

        public PlanModel model() {
            return model;
        }

        /** The price of each action this plan was solved with; NaN for an action left out. */
        public double cost(PlanAction a) {
            return cost[a.ordinal()];
        }

        /** The expected cost from state {@code s} to the goal; {@link #UNREACHABLE} when it can't be reached. */
        public double value(int s) {
            return value[s];
        }

        /** The expected cost of taking {@code a} in {@code s} and then following the plan; infinite when unusable. */
        public double q(int s, PlanAction a) {
            return q[s][a.ordinal()];
        }

        /** The best action in {@code s}; null at the goal or when nothing helps. */
        public PlanAction best(int s) {
            List<PlanAction> r = ranked(s);
            return r.isEmpty() ? null : r.get(0);
        }

        /** The usable actions of {@code s}, best first (for "short on X: the next best is Y"). */
        public List<PlanAction> ranked(int s) {
            List<PlanAction> out = new ArrayList<>();
            if (model.terminal(s)) return out;
            for (PlanAction a : ACTION) if (Double.isFinite(q[s][a.ordinal()])) out.add(a);
            out.sort(Comparator.comparingDouble(a -> q[s][a.ordinal()]));
            return out;
        }

        /**
         * The action values of a concrete item, by simulation from the item itself: for an item the model has no state for
         * (more lines than an orb rolls), or to rank the player's own item exactly. Infinite for an unusable action.
         */
        public double[] q(PlanModel.Item it, SplittableRandom r, int samples) {
            double[] out = new double[ACTION.length];
            for (PlanAction a : ACTION) {
                double c = cost[a.ordinal()];
                if (Double.isNaN(c) || !model.usable(a, it)) {
                    out[a.ordinal()] = UNREACHABLE;
                    continue;
                }
                double sum = 0;
                for (int i = 0; i < samples; i++) {
                    PlanModel.Item x = it.copy();
                    model.apply(a, x, r);
                    int s = model.find(x);
                    sum += model.done(x) ? 0 : s < 0 ? HUGE : value[s];
                }
                double v = c + sum / samples;
                out[a.ordinal()] = v >= HUGE ? UNREACHABLE : v;
            }
            return out;
        }
    }

    /** Solves the model with one price per action (by ordinal); NaN leaves an action out. */
    public static Policy solve(PlanModel m, double[] cost) {
        int n = m.states();
        double[] v = new double[n];
        for (int sweep = 0; sweep < MAX_SWEEPS; sweep++) {
            double delta = 0;
            for (int s = 0; s < n; s++) {
                if (m.terminal(s)) continue;
                double best = HUGE;
                for (PlanAction a : ACTION) {
                    double q = q(m, cost, v, s, a);
                    if (q < best) best = q;
                }
                double d = Math.abs(best - v[s]) / Math.max(1, best);
                if (d > delta) delta = d;
                v[s] = best;
            }
            if (delta < TOLERANCE) break;
        }
        double[][] q = new double[n][ACTION.length];
        for (int s = 0; s < n; s++) {
            if (v[s] >= HUGE / 2) v[s] = UNREACHABLE;
            for (PlanAction a : ACTION) {
                double x = m.terminal(s) ? UNREACHABLE : q(m, cost, v, s, a);
                q[s][a.ordinal()] = x >= HUGE / 2 ? UNREACHABLE : x;
            }
        }
        return new Policy(m, cost.clone(), v, q);
    }

    /** The value of {@code a} in {@code s}, the action's own repeat (no change) solved in closed form. */
    private static double q(PlanModel m, double[] cost, double[] v, int s, PlanAction a) {
        double c = cost[a.ordinal()];
        int[] nx = m.next(s, a);
        if (Double.isNaN(c) || nx == null) return HUGE;
        double[] p = m.prob(s, a);
        double stay = 0, rest = 0;
        for (int i = 0; i < nx.length; i++) {
            if (nx[i] == s) stay += p[i];
            else rest += p[i] * Math.min(HUGE, v[nx[i]]);
        }
        if (stay >= 1 - 1e-12) return HUGE;
        return Math.min(HUGE, (c + rest) / (1 - stay));
    }

    private PlanSolver() {}
}
