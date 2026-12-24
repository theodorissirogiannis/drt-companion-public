package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** The player died (once per death: the death-penalty line and the health check are de-duplicated). {@code dimension} is the dimension id; the position is where they stood. */
public record PlayerDied(double x, double y, double z, String dimension) implements Fact {
    public static final Id ID = Id.of("capture", "player_died");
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
