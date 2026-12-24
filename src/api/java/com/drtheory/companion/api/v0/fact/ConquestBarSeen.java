package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** DR's boss bar whose text mentions a conquest was read (its raw text, legacy codes kept); the bar itself stays vanilla's. */
public record ConquestBarSeen(String raw) implements Fact {
    public static final Id ID = Id.of("hud", "conquest_bar");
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
