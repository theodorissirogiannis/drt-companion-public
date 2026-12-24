package com.drtheory.companion.platform.mixin;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Moves a slot (client side only: its number and the clicks on it stay), for the restyled player inventory. */
@Mixin(Slot.class)
public interface SlotAccessor {
    @Mutable
    @Accessor("x")
    void drt$setX(int x);

    @Mutable
    @Accessor("y")
    void drt$setY(int y);
}
