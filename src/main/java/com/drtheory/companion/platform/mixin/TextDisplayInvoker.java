package com.drtheory.companion.platform.mixin;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Debug logging: text displays (modern holograms) — the text getter is private. */
@Mixin(Display.TextDisplay.class)
public interface TextDisplayInvoker {
    @Invoker("getText")
    Component drt$getText();

    /** Drops the laid-out lines vanilla keeps until the display's data changes, so the next frame lays the text out again. */
    @Accessor("clientDisplayCache")
    void drt$setCache(Display.TextDisplay.CachedInfo cache);
}
