package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.platform.GameHooks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Inventory / chest / bank / shop slots: tier-coloured fill + rarity-coloured outline behind the item. */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {

    @Inject(method = "extractSlot", at = @At("HEAD"))
    private void drt$slotOverlay(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        GameHooks.slot(g, slot.getItem(), slot.x, slot.y);
    }
}
