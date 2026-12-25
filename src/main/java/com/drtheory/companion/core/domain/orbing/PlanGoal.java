package com.drtheory.companion.core.domain.orbing;

import java.util.List;
import java.util.Set;

/**
 * What the player wants: the item's kind (SWORD, CHESTPLATE, ...), rarity and tier, and the wanted bonus types (at most the
 * rarity's cap, at most one per exclusive family). Only the wanted lines count; the other lines may be anything.
 *
 * <p>A wanted type of a family an affix converts (element, vs., defence, find) is reached by any member of its family, and a
 * wanted attribute by any attribute: the end step converts them. A type in {@code exact} must roll as itself (the
 * "keep orbing for the exact element" choice). {@code imprint} allows imprint clicks and Greater Nullification.
 */
public record PlanGoal(String kind, String rarity, int tier, List<String> wanted, Set<String> exact, boolean imprint) {
    public PlanGoal {
        wanted = List.copyOf(wanted);
        exact = Set.copyOf(exact);
    }

    public PlanGoal(String kind, String rarity, int tier, List<String> wanted, boolean imprint) {
        this(kind, rarity, tier, wanted, Set.of(), imprint);
    }

    /** The same goal with {@code type} wanted exactly. */
    public PlanGoal exactly(String type) {
        java.util.Set<String> e = new java.util.HashSet<>(exact);
        e.add(type);
        return new PlanGoal(kind, rarity, tier, wanted, e, imprint);
    }
}
