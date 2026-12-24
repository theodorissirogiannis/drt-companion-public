package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** The chest's reward was the Miscellaneous one; the map marks the chest Miscellaneous. */
public record ChestRewarded(int x, int y, int z) implements Fact {
    public static final Id ID = Id.of("capture", "chest_rewarded");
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
