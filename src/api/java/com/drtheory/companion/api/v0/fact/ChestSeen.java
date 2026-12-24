package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** A chest block was found by a chunk scan, with its block state; the map records it unless world sampling is paused. */
public record ChestSeen(int x, int y, int z, String block, String state, boolean ominous) implements Fact {
    public static final Id ID = Id.of("capture", "chest_seen");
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
