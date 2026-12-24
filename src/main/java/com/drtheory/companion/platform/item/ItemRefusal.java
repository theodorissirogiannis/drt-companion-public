package com.drtheory.companion.platform.item;

import net.minecraft.world.item.ItemStack;

/**
 * A module's veto on an item: the protection module provides it as a service, and the modules that act on items
 * (augment, orbing) ask it through {@link ItemRefusals} before they start.
 */
public interface ItemRefusal {

    /** Whether the modules must not act on {@code st}. */
    boolean refuses(ItemStack st);

    /** Why {@link #refuses} says yes, as a colored line for the module's status. */
    String reason();
}
