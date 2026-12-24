package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;
import java.util.List;

/** A kill line whose victim is the player: kept for the death message that follows it. {@code weaponLore} is the weapon's lore lines. */
public record PlayerSlain(String victim, String killer, String weapon, List<String> weaponLore, String raw)
        implements Fact {
    public static final Id ID = Id.of("capture", "player_slain");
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
