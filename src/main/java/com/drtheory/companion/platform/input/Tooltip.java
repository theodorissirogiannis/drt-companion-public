package com.drtheory.companion.platform.input;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * An item tooltip being built; handlers may add to {@code lines}.
 *
 * @param stack the item
 * @param lines the tooltip lines so far, the live list
 */
public record Tooltip(ItemStack stack, List<Component> lines) {}
