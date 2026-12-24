package com.drtheory.companion.platform.mixin;

import com.drtheory.companion.core.domain.DrContainerLayout;
import com.drtheory.companion.platform.ContainerLook;
import com.drtheory.companion.platform.GameHooks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Inventory / chest / bank / shop slots: the restyled screens' slot well, then the tier-coloured fill + rarity-coloured outline
 * behind the item.
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {

    /** A 9x6 container's vanilla image height (114 plus six rows). */
    private static final int CHEST_HEIGHT = 222;

    /** Where the hidden row's slots go: never under the mouse. */
    private static final int OFF_SCREEN = -10_000;

    /**
     * A DR merchant or consumables window has an empty row 1: the restyle moves its slots off screen, the slots below it up, and
     * shortens the image (client side only; slot numbers stay). Guarded by the vanilla height, so a resize (a second init) does not shift twice.
     */
    @Inject(method = "init", at = @At("HEAD"))
    private void drt$compactRows(CallbackInfo ci) {
        AbstractContainerScreen<?> self = (AbstractContainerScreen<?>) (Object) this;
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) self;
        if (acc.drt$imageHeight() != CHEST_HEIGHT || !ContainerLook.compactsRows(self)) return;
        int shift = DrContainerLayout.COMPACT_SHIFT;
        for (Slot slot : self.getMenu().slots) {
            SlotAccessor a = (SlotAccessor) slot;
            if (slot.index >= 2 * DrContainerLayout.GRID_COLUMNS) a.drt$setY(slot.y - shift);
            // The empty row 1 goes off screen: left in place it would lie over the row moved into its place and take
            // its clicks.
            else if (slot.index >= DrContainerLayout.GRID_COLUMNS) a.drt$setY(OFF_SCREEN);
        }
        acc.drt$setImageHeight(CHEST_HEIGHT - shift);
        acc.drt$setInventoryLabelY(acc.drt$inventoryLabelY() - shift);
    }

    @Inject(method = "extractSlot", at = @At("HEAD"))
    private void drt$slotOverlay(GuiGraphicsExtractor g, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
        ContainerLook.slot(g, slot.index, slot.hasItem(), slot.x, slot.y);
        GameHooks.slot(g, slot.getItem(), slot.index, slot.x, slot.y);
    }
}
