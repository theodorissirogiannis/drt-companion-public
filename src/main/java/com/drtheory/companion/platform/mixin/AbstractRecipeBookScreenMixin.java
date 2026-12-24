package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.ContainerLook;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The restyled player inventory has no recipe book button (there is no crafting on DR).
 */
@Mixin(AbstractRecipeBookScreen.class)
public abstract class AbstractRecipeBookScreenMixin {

    @Inject(method = "initButton", at = @At("HEAD"), cancellable = true)
    private void drt$noRecipeButton(CallbackInfo ci) {
        if ((Object) this instanceof InventoryScreen s && ContainerLook.restyled(s)) ci.cancel();
    }
}
