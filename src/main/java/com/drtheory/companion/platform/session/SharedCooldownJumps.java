package com.drtheory.companion.platform.session;

import com.drtheory.companion.core.combat.CooldownJumps;

/**
 * The one {@link CooldownJumps} of the game: the HUD feeds it the class ability's overlay steps, the kill tracker the kills and
 * the combat module reads the procs, so none of them depends on another. Forgotten on disconnect by the combat tracker's reset.
 */
public final class SharedCooldownJumps {

    private static final CooldownJumps INSTANCE = new CooldownJumps();

    private SharedCooldownJumps() {}

    /** The shared service. */
    public static CooldownJumps get() {
        return INSTANCE;
    }
}
