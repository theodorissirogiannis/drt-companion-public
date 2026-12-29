package com.drtheory.companion.core.dry;

import com.drtheory.companion.core.domain.event.DomainEvent;

/**
 * What the dry tally counts, as events: capture publishes them as it sees kills, named-elite kills, gear drops and completed dungeons,
 * and {@code PastActivity} lists the recorded ones in the same form. The dry module turns them into {@link DryTally} changes.
 */
public sealed interface DryFacts extends DomainEvent {

    /** When it happened, epoch ms. */
    long t();

    /** A kill of yours of tier {@code tier} of the mob {@code name} at ({@code x}, {@code z}) in dimension {@code dim}. */
    record Kill(long t, String dim, int tier, String name, double x, double z) implements DryFacts {}

    /** A named elite was killed (once per kill). */
    record EliteKill(long t, String elite) implements DryFacts {}

    /**
     * A gear item reached the inventory: whether it is yours ({@code mine}), its origin category, tier, effective rarity, its
     * {@code dr:custom_set} (or null) and clean name.
     */
    record GearDrop(long t, boolean mine, String originCategory, int tier, String rarity, String set, String itemName)
            implements DryFacts {}

    /** A dungeon run was completed; {@code mythic} when a mythic gear piece is among its rewards. */
    record DungeonDone(long t, String dungeon, boolean mythic) implements DryFacts {}
}
