package com.drtheory.companion.platform.hudtext;

import net.minecraft.network.chat.Component;

/** How a boss bar's text reads once the HUD's parser has decoded it, as a service the host provides (the debug capture's hud rows ask for it). */
@FunctionalInterface
public interface BarDescriber {

    /** The decoded description of {@code bar}. */
    String describe(Component bar);
}
