package com.drtheory.companion.platform.item;

import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The stack of the container slot the host is drawing right now. {@code UiSlot} is Minecraft-free, so a
 * Minecraft-aware module that decorates a slot (tier, rarity, protection) reads the stack here while its slot model
 * runs. Set by the host around one slot's drawing and cleared after it.
 */
public final class DrawnSlot {

    private static ItemStack current = ItemStack.EMPTY;

    /** The stack being drawn; empty outside a slot's drawing. */
    public static ItemStack stack() {
        return current;
    }

    /** Sets the drawn stack ({@code null} clears it). */
    public static void set(@Nullable ItemStack stack) {
        current = stack == null ? ItemStack.EMPTY : stack;
    }

    private DrawnSlot() {}
}
