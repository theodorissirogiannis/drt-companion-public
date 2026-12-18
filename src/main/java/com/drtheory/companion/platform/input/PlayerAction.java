package com.drtheory.companion.platform.input;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The player's own attack or use on the client side (Fabric's interaction callbacks).
 *
 * @param kind which callback
 * @param player the acting player
 * @param entity the attacked entity (ATTACK_ENTITY), else null
 * @param pos the block (ATTACK_BLOCK, USE_BLOCK), else null
 * @param state the block's state when it was used (USE_BLOCK), else null
 */
public record PlayerAction(Kind kind, Player player, Entity entity, BlockPos pos, BlockState state) {

    /** Which callback fired. */
    public enum Kind {
        ATTACK_ENTITY,
        ATTACK_BLOCK,
        USE_BLOCK
    }
}
