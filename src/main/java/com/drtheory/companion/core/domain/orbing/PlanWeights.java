package com.drtheory.companion.core.domain.orbing;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Learned type weights: the bundled baseline of an item kind with the player's own Alteration and Augmentation outcomes on
 * that kind blended in. The baseline counts as {@link #PRIOR} rolls, so the player's data takes over gradually.
 */
public final class PlanWeights {

    /** How many rolls the baseline is worth: it is measured (thousands of sampled Alteration rolls), so it counts heavily. */
    public static final double PRIOR = 1000;

    /**
     * The weights after {@code rolls} observed rolls in which each type appeared {@code seen} times: a type's baseline weight
     * scaled by how its blended share compares with its baseline share.
     */
    public static Map<String, Double> learned(
            Map<String, BonusRules.TypeWeight> base, Map<String, Integer> seen, int rolls, double prior) {
        Map<String, Double> out = new LinkedHashMap<>();
        for (BonusRules.TypeWeight t : base.values()) {
            if (t.share() <= 0 || rolls <= 0) {
                out.put(t.id(), t.weight());
                continue;
            }
            int n = seen.getOrDefault(t.id(), 0);
            double blended = (prior * t.share() + n) / (prior + rolls);
            out.put(t.id(), t.weight() * blended / t.share());
        }
        return out;
    }

    private PlanWeights() {}
}
