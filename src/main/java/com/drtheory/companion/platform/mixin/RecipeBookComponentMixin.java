package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.ContainerLook;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.world.inventory.InventoryMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The player inventory's recipe book never shows while the inventory is restyled, even when the player left it open: the screen
 * then does not shift aside, draws no panel and takes no clicks or keys for it. Nothing is sent to the server.
 */
@Mixin(RecipeBookComponent.class)
public abstract class RecipeBookComponentMixin {

    @Shadow
    @Final
    protected net.minecraft.world.inventory.RecipeBookMenu menu;

    @Inject(method = "isVisible", at = @At("HEAD"), cancellable = true)
    private void drt$noInventoryRecipeBook(CallbackInfoReturnable<Boolean> cir) {
        if (menu instanceof InventoryMenu && ContainerLook.restyledInventory()) cir.setReturnValue(false);
    }
}
