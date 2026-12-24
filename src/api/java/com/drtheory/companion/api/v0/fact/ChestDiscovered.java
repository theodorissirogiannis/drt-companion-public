package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** A particle typed a trial spawner or vault at the block (published by the run); the map records the chest. */
public record ChestDiscovered(int x, int y, int z, String block, String type) implements Fact {
    public static final Id ID = Id.of("capture", "chest_discovered");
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
