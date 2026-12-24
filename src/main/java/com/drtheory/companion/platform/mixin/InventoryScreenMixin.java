package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.core.domain.InventoryLayout;
import com.drtheory.companion.platform.ContainerLook;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The restyled player inventory ({@link InventoryLayout}): before the screen sizes itself its slots are put in the restyled (or,
 * with the setting off, the vanilla) places and its image gets the matching height; the "Crafting" label is not drawn and the
 * player model moves down to stay between the columns.
 */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {

    @Inject(method = "init", at = @At("HEAD"))
    private void drt$layout(CallbackInfo ci) {
        InventoryScreen self = (InventoryScreen) (Object) this;
        boolean restyled = ContainerLook.restyledInventory();
        ((AbstractContainerScreenAccessor) self).drt$setImageHeight(InventoryLayout.height(restyled));
        for (Slot slot : self.getMenu().slots) {
            InventoryLayout.Pos p = InventoryLayout.of(slot.index, restyled);
            if (p == null) continue;
            SlotAccessor a = (SlotAccessor) slot;
            a.drt$setX(p.x());
            a.drt$setY(p.y());
        }
    }

    @Inject(method = "extractLabels", at = @At("HEAD"), cancellable = true)
    private void drt$noCraftingLabel(GuiGraphicsExtractor g, int mouseX, int mouseY, CallbackInfo ci) {
        if (ContainerLook.restyled((InventoryScreen) (Object) this)) ci.cancel();
    }

    @ModifyArg(
            method = "extractBackground",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/screens/inventory/InventoryScreen;extractEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIIFFFLnet/minecraft/world/entity/LivingEntity;)V"),
            index = 2)
    private int drt$modelTop(int y0) {
        return ContainerLook.restyled((InventoryScreen) (Object) this) ? y0 + InventoryLayout.MODEL_SHIFT : y0;
    }

    @ModifyArg(
            method = "extractBackground",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/gui/screens/inventory/InventoryScreen;extractEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIIFFFLnet/minecraft/world/entity/LivingEntity;)V"),
            index = 4)
    private int drt$modelBottom(int y1) {
        return ContainerLook.restyled((InventoryScreen) (Object) this) ? y1 + InventoryLayout.MODEL_SHIFT : y1;
    }
}
