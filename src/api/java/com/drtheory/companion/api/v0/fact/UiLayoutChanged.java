package com.drtheory.companion.api.v0.fact;

import com.drtheory.companion.core.id.Id;

/** The UI host moved or resized the contribution {@code contribution}; an owner that caches its position can read it again. */
public record UiLayoutChanged(Id contribution) implements Fact {
    public static final Id ID = Id.of("ui", "layout_changed");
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
