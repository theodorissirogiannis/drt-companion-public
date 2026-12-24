package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** An item the player holds changed its enchant data (same dupe id): what the enchant streak reads before and after. */
public record ItemEnchanted(EnchantStats before, EnchantStats after) implements Fact {
    public static final Id ID = Id.of("capture", "item_enchanted");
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
