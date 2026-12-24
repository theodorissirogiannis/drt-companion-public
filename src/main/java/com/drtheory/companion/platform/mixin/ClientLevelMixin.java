package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.GameHooks;
import com.drtheory.companion.platform.input.BlockChanged;
import com.drtheory.companion.platform.input.Inputs;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Map P1 block-change tap. {@code ClientLevel.sendBlockUpdated} runs after the client chunk took a changed block
 * (single block updates, section updates and local placing / breaking all go through Level.setBlock -> this), and does
 * nothing but tell the renderer, so a head injection adds one cheap call: {@code ChunkScanner#onBlockChanged} filters
 * out changes far below the surface and puts the chunk into a de-duplicating queue.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {

    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void drt$mapBlockChanged(
            BlockPos pos, BlockState oldState, BlockState newState, int flags, CallbackInfo ci) {
        GameHooks.run(
                "blockChanged",
                () -> Inputs.dispatch(new BlockChanged((ClientLevel) (Object) this, pos, oldState, newState)));
    }
}
