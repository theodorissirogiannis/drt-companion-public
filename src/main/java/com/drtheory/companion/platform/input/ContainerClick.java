package com.drtheory.companion.platform.input;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;

/**
 * A container click about to be sent (mouse, drag, number key, drop, or one of the mod's own modules); a handler that
 * consumes it cancels the click.
 */
public record ContainerClick(int containerId, int slot, int button, ContainerInput input, Player player) {}
