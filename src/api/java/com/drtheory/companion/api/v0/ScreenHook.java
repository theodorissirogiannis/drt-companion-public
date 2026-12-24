package com.drtheory.companion.api.v0;

import net.minecraft.client.gui.screens.Screen;

/**
 * What a module does when a screen opens (or is re-initialised after a resize): it decides whether the screen is
 * its own, and hooks that screen's input through {@code inputs}. Runs under the failure guard, and not at all while
 * the module is not active. Experimental (API v0).
 */
@FunctionalInterface
public interface ScreenHook {

    /** Called after the screen's {@code init}; nothing is hooked unless this adds it. */
    void init(Screen screen, ScreenInputs inputs);
}
