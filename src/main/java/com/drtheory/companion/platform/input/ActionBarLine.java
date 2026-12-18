package com.drtheory.companion.platform.input;

import net.minecraft.network.chat.Component;

/** The server's action bar text, as the {@code setActionBarText} packet carried it. */
public record ActionBarLine(Component text) {}
