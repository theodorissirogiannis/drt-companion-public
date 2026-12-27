package com.drtheory.companion.platform.session;

import com.drtheory.companion.core.combat.AbilityState;

/**
 * The one {@link AbilityState} of the game: the core's chat table writes it from every chat line (one writer), and the passives,
 * the ability slots and the combat module read it, so none of them depends on another. Kept across a world change, cleared on
 * disconnect.
 */
public final class SharedAbilities {

    private static final AbilityState INSTANCE = new AbilityState();

    private SharedAbilities() {}

    /** The shared state. */
    public static AbilityState get() {
        return INSTANCE;
    }
}
