package com.drtheory.companion.platform;

import com.drtheory.companion.platform.mixin.AbstractContainerScreenAccessor;
import net.minecraft.client.gui.screens.Screen;

/** Where a container screen's background sits (the recipe book shifts the inventory). */
public final class Screens {

    private Screens() {}

    /** The x of the screen's background; the screen must be an {@code AbstractContainerScreen}. */
    public static int left(Screen s) {
        return ((AbstractContainerScreenAccessor) s).drt$leftPos();
    }

    /** The y of the screen's background; the screen must be an {@code AbstractContainerScreen}. */
    public static int top(Screen s) {
        return ((AbstractContainerScreenAccessor) s).drt$topPos();
    }
}
