package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** A chest block's state changed; the map records the new state. */
public record ChestStateChanged(int x, int y, int z, String block, String state, boolean ominous) implements Fact {
    public static final Id ID = Id.of("capture", "chest_state_changed");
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
