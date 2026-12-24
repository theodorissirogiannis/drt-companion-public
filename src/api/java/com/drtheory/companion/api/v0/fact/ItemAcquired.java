package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** An item the player gathered (picked up or crafted, not moved): {@code amount} of {@code cleanName} from {@code source}. */
public record ItemAcquired(String cleanName, int amount, String source) implements Fact {
    public static final Id ID = Id.of("capture", "item_acquired");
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
