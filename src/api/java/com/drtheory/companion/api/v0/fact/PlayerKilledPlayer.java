package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** Any player killed another player (a chat kill line whose killer is a player, you included; a mob's kill is no such fact). */
public record PlayerKilledPlayer(String killer, String victim) implements Fact {
    public static final Id ID = Id.of("capture", "player_killed_player");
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
