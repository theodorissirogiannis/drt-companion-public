package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** The player killed another player; {@code runKills} is their kills in this run, this one included. */
public record PvpKill(String victim, int runKills) implements Fact {
    public static final Id ID = Id.of("capture", "pvp_kill");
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
