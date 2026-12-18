package com.drtheory.companion.platform.input;

import net.minecraft.client.multiplayer.ClientLevel;

/** A chunk of the client level finished loading. */
public record ChunkLoaded(ClientLevel level, int x, int z) {}
