package com.drtheory.companion.feature.qol.death;

import com.drtheory.companion.api.v0.ColourToken;
import com.drtheory.companion.api.v0.ui.ThemeRole;
import com.drtheory.companion.core.id.Id;

/** The death module's colour tokens ({@code drtcompanion:death/<name>}). */
final class DeathTokens {

    private static final Id OWNER = Id.parse("drtcompanion:death");

    /** The death message. */
    static final ColourToken DEATH = ColourToken.of(OWNER, "death", 0xFFFF5555, ThemeRole.DANGER);
    /** The kill message. */
    static final ColourToken KILL = ColourToken.of(OWNER, "kill", 0xFFFFD24A, ThemeRole.WARNING);

    private DeathTokens() {}
}
