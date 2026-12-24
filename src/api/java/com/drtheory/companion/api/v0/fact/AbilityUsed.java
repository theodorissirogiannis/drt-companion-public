package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** A line the ability timers act on: the player's own ability activated / worn off, or an ability on cooldown. */
public record AbilityUsed(String clean, String player) implements Fact {
    public static final Id ID = Id.of("ability", "used");
    public static final int VERSION = 1;

    @Override
    public Id id() {
        return ID;
    }

    @Override
    public int version() {
        return VERSION;
    }
}
