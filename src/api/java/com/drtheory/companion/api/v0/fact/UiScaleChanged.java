package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** The UI host changed the scale of the contribution {@code contribution}. */
public record UiScaleChanged(Id contribution) implements Fact {
    public static final Id ID = Id.of("ui", "scale_changed");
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
