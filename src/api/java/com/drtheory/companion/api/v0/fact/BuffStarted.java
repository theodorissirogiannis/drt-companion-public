package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** A fish buff started: {@code kind} (Luck / Agility / Other), its text and its length. */
public record BuffStarted(String kind, String name, int seconds) implements Fact {
    public static final Id ID = Id.of("buff", "started");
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
