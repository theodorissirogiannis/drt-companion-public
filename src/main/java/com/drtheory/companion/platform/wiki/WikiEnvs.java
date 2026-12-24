package com.drtheory.companion.platform.wiki;

import net.minecraft.client.gui.Font;

/**
 * The wiki viewer's link to the game, as a service: the host provides it (it reads the map's data, which the wiki module
 * sits below), and the wiki module's screen asks it for one {@link WikiEnv} per window.
 */
@FunctionalInterface
public interface WikiEnvs {

    /** The environment of a window that measures and wraps with this font. */
    WikiEnv forFont(Font font);
}
