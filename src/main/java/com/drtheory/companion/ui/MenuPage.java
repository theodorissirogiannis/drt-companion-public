package com.drtheory.companion.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;

/**
 * A screen of the mod's menu (welcome, changelog, settings, a module's screen...). Pages replace each other, so one Escape
 * closes the whole menu back to {@link #origin()}: the screen the player was on before the first page opened (the game is
 * {@code null}).
 */
public interface MenuPage {

    /** The screen Escape returns to (null: the game). */
    @Nullable
    Screen origin();

    /**
     * The screen a page opened now should return to: {@code parent} (or, when it is null, the screen open now) when that is
     * not a menu page, otherwise that page's own origin.
     */
    static @Nullable Screen resolve(@Nullable Screen parent) {
        return resolve(parent, Minecraft.getInstance().gui.screen());
    }

    /** {@link #resolve(Screen)} with the screen open now given (pure). */
    static @Nullable Screen resolve(@Nullable Screen parent, @Nullable Screen current) {
        Screen from = parent != null ? parent : current;
        return from instanceof MenuPage page ? page.origin() : parent;
    }
}
