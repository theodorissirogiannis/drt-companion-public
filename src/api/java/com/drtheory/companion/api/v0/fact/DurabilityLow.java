package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** DR's low-durability warning for {@code item}, at {@code pct} percent. */
public record DurabilityLow(String item, int pct) implements Fact {
    public static final Id ID = Id.of("durability", "low");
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
