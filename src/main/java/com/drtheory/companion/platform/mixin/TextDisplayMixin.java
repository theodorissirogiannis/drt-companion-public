package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.GameHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Hides DR's nameplate health line while DRT draws its own: see {@link GameHooks}. */
@Mixin(Display.TextDisplay.class)
public abstract class TextDisplayMixin {

    @WrapOperation(
            method = "cacheDisplay",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/entity/Display$TextDisplay$TextRenderState;text()Lnet/minecraft/network/chat/Component;"))
    private Component drt$withoutHealthLine(Display.TextDisplay.TextRenderState state, Operation<Component> original) {
        return GameHooks.nameplate(original.call(state), ((Entity) (Object) this).getVehicle());
    }
}
