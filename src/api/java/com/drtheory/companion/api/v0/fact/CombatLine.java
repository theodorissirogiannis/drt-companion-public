package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** A damage dealt / taken, heal or combat-notice line (clean text), as {@code LineKinds.isCombatLine} reads it. */
public record CombatLine(String clean) implements Fact {
    public static final Id ID = Id.of("combat", "line");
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
