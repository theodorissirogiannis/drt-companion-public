package com.drtheory.companion.platform.input;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** A block of the client level changed (single updates, section updates, local placing and breaking). */
public record BlockChanged(ClientLevel level, BlockPos pos, BlockState oldState, BlockState newState) {}
