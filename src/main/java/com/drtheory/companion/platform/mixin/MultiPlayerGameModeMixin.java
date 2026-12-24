package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.GameHooks;
import com.drtheory.companion.platform.input.ContainerClick;
import com.drtheory.companion.platform.input.Inputs;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Every container click (mouse, drag, number key, Q, our own modules) passes here before its packet is built: the Protection guard. */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {

    @Inject(method = "handleContainerInput", at = @At("HEAD"), cancellable = true)
    private void drt$protection(
            int containerId, int slotNum, int buttonNum, ContainerInput input, Player player, CallbackInfo ci) {
        // A failing guard cancels inside Inputs (fail closed); a failing observer after it must not break the click.
        if (GameHooks.call(
                "containerClick",
                () -> Inputs.dispatch(new ContainerClick(containerId, slotNum, buttonNum, input, player)),
                () -> false)) ci.cancel();
    }
}
