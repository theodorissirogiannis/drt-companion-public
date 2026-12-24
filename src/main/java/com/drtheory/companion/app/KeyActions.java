package com.drtheory.companion.app;

import com.drtheory.companion.api.v0.ModuleContext;
import com.drtheory.companion.app.host.KeyRegistry;
import com.drtheory.companion.app.menu.GuiWelcome;
import com.drtheory.companion.platform.input.KeyBindings;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/**
 * What the keys do: declares the mappings through the module context (the host registers them with the game, see
 * {@code KeyRegistry}); each tick the host runs the action of every key pressed.
 */
public final class KeyActions {

    private static volatile @Nullable KeyRegistry keys;

    /** Declares the core's mappings (the map module adds the map and minimap keys, the run module the dump and run keys). */
    public static void register(ModuleContext ctx, KeyRegistry registry) {
        keys = registry;
        KeyBindings.init();
        declare(ctx);
    }

    /** The key mappings and what each does; their translation keys and default keys are pinned by {@code KeyActionsTest}. */
    static void declare(ModuleContext ctx) {
        ModuleContext.Keys k = ctx.keys();
        k.mapping("toggle-hud", "key.drtcompanion.toggleHud", InputConstants.KEY_NUMPAD6, SessionControl::toggleHud);
        k.mapping("run-history", "key.drtcompanion.runHistory", InputConstants.KEY_NUMPAD8, () -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.gui.screen() == null) GuiWelcome.openMenu(mc);
        });
    }

    public static void tick(Minecraft mc) {
        KeyBindings.migrateOnce(mc);
        KeyRegistry k = keys;
        if (k != null) k.tick();
    }

    private KeyActions() {}
}
