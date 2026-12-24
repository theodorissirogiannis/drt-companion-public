package com.drtheory.companion.ui;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.core.id.Id;

/** The colour tokens of the restyled containers ({@code drtcompanion:containers/<name>}); the panel and its edge are the core's. */
public final class ContainerTokens {

    private static final Id OWNER = Id.parse("drtcompanion:containers");

    /** The edge of a slot well. */
    public static final ColourToken WELL_EDGE = ColourToken.of(OWNER, "well_edge", 0xFF2A3342, ThemeRole.EDGE);

    /** The fill of the player model's box and of a slot well: darker than the panel. */
    public static final ColourToken WELL = ColourToken.of(OWNER, "well", 0xFF080B10, ThemeRole.FIELD);

    private ContainerTokens() {}
}
