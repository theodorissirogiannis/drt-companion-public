package com.drtheory.companion.platform.session;

import com.drtheory.companion.core.combat.TargetAilments;

/**
 * The one {@link TargetAilments} of the game: the combat module writes it, any feature reads it (the plate icons), so no
 * feature depends on combat. Forgotten on disconnect by the combat tracker's reset and by the core's reset list.
 */
public final class SharedAilments {

    private static final TargetAilments INSTANCE = new TargetAilments();

    private SharedAilments() {}

    /** The shared service. */
    public static TargetAilments get() {
        return INSTANCE;
    }
}
