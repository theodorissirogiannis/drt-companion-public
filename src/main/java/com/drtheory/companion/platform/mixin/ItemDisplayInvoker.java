package com.drtheory.companion.platform.mixin;

import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Debug logging: item displays (floating item models) — the stack getter is private. */
@Mixin(Display.ItemDisplay.class)
public interface ItemDisplayInvoker {
    @Invoker("getItemStack")
    ItemStack drt$getItemStack();
}
