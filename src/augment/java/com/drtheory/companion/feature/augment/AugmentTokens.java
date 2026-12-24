package com.drtheory.companion.feature.augment;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.core.id.Id;

/** The augment module's colour tokens ({@code drtcompanion:augment/<name>}): the UI colours its screens share. */
public final class AugmentTokens {

    private static final Id OWNER = Id.parse("drtcompanion:augment");

    /** Augment progress and chart blue. */
    public static final ColourToken PROGRESS_BLUE =
            ColourToken.of(OWNER, "progress_blue", 0xFF4F6BFF, ThemeRole.ACCENT);

    private AugmentTokens() {}

    /** A data colour (a rarity's or a chart bar's) as a token named after its value. */
    public static ColourToken data(int argb) {
        return ColourToken.fixed(OWNER, "data_" + Integer.toHexString(argb), argb);
    }
}
