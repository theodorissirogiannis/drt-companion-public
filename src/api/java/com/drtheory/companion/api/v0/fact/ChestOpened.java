package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** An opening of the chest at or near the block (unlock message or block change); the map records it. */
public record ChestOpened(int x, int y, int z) implements Fact {
    public static final Id ID = Id.of("capture", "chest_opened");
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
