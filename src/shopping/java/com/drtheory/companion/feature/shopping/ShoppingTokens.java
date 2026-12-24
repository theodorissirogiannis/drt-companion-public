package com.drtheory.companion.feature.shopping;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.core.id.Id;

/** The shopping module's colour tokens ({@code drtcompanion:shopping/<name>}): the UI colours its screens share. */
public final class ShoppingTokens {

    private static final Id OWNER = Id.parse("drtcompanion:shopping");

    /** Shop gold. */
    public static final ColourToken GOLD = ColourToken.of(OWNER, "gold", 0xFFFFD34D, ThemeRole.WARNING);

    /** The wash over a flagged slot. */
    public static final ColourToken GOLD_FILL = ColourToken.of(OWNER, "gold_fill", 0x40FFD34D, ThemeRole.WARNING);

    private ShoppingTokens() {}
}
