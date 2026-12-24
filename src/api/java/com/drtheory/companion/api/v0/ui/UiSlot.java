package com.drtheory.companion.api.v0.ui;

import com.drtheory.companion.core.id.Id;

/**
 * The slot a {@link UiSurface#SLOT} contribution decorates.
 *
 * <p>Minecraft-aware modules read the slot's stack through the platform accessor {@code DrawnSlot.stack()} while their
 * slot model runs.
 *
 * @param index the slot's index in its container
 * @param item the registry id of the item in it ({@code minecraft:air} when empty)
 * @param count the stack size
 */
public record UiSlot(int index, Id item, int count) {}
