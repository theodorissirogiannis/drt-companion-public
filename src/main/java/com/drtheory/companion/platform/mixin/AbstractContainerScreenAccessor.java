package com.drtheory.companion.platform.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where a container screen's background sits (the recipe book shifts the inventory), for panels drawn beside it. */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
    @Accessor("leftPos")
    int drt$leftPos();

    @Accessor("topPos")
    int drt$topPos();

    @Accessor("imageWidth")
    int drt$imageWidth();

    @Accessor("imageHeight")
    int drt$imageHeight();

    /** The player inventory grows its image (the restyled layout); the field is final in the game. */
    @Mutable
    @Accessor("imageHeight")
    void drt$setImageHeight(int h);

    @Accessor("inventoryLabelY")
    int drt$inventoryLabelY();

    @Accessor("inventoryLabelY")
    void drt$setInventoryLabelY(int y);
}
