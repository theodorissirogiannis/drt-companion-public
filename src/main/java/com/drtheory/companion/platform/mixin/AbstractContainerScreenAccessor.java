package com.drtheory.companion.platform.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where a container screen's background sits (the recipe book shifts the inventory), for panels drawn beside it. */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
    @Accessor("leftPos")
    int drt$leftPos();

    @Accessor("topPos")
    int drt$topPos();
}
