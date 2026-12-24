package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/**
 * A step of a hearthstone / teleport cast. {@code what} is the destination on {@link Phase#START}, empty otherwise;
 * {@code seconds} is the countdown on {@link Phase#TICK}, 0 otherwise.
 */
public record HearthCast(Phase phase, String what, int seconds) implements Fact {
    public static final Id ID = Id.of("hearth", "cast");
    public static final int VERSION = 1;

    /** Which line of the cast this is. */
    public enum Phase {
        START,
        TICK,
        CANCEL
    }

    @Override
    public Id id() {
        return ID;
    }

    @Override
    public int version() {
        return VERSION;
    }
}
