package com.drtheory.companion.platform;

import com.drtheory.companion.platform.mixin.ItemDisplayInvoker;
import com.drtheory.companion.platform.mixin.TextDisplayInvoker;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.ItemStack;

/** The content of display entities, whose getters are private in vanilla. */
public final class Displays {

    private Displays() {}

    /** The text a text display shows. */
    public static Component text(Display.TextDisplay td) {
        return ((TextDisplayInvoker) td).drt$getText();
    }

    /** Forgets the lines laid out for {@code td}: the next frame runs the nameplate hook on its text again. */
    public static void relayout(Display.TextDisplay td) {
        ((TextDisplayInvoker) td).drt$setCache(null);
    }

    /** The stack an item display shows. */
    public static ItemStack item(Display.ItemDisplay id) {
        return ((ItemDisplayInvoker) id).drt$getItemStack();
    }
}
