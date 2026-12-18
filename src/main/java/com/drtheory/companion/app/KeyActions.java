package com.drtheory.companion.app;

import com.drtheory.companion.app.menu.GuiWelcome;
import com.drtheory.companion.feature.map.view.GuiMap;
import com.drtheory.companion.feature.map.view.MiniMapConfig;
import com.drtheory.companion.feature.run.InventoryWatcher;
import com.drtheory.companion.feature.run.RunTracker;
import com.drtheory.companion.platform.input.KeyBindings;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/** What the keys do: registers the bindings ({@link KeyBindings}), then each tick runs the action of every key pressed. */
public final class KeyActions {

    public static void register() {
        KeyBindings.register();
        // Keybinds don't fire inside screens — read the dump key there so bank / chest contents can be sampled.
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof AbstractContainerScreen<?>)) return;
            ScreenKeyboardEvents.afterKeyPress(screen).register((s, key) -> {
                if (KeyBindings.dump().matches(key)) InventoryWatcher.manualDump(true);
            });
        });
    }

    public static void tick(Minecraft mc) {
        KeyBindings.migrateOnce(mc);
        while (KeyBindings.toggleHud().consumeClick()) SessionControl.toggleHud();
        while (KeyBindings.dump().consumeClick()) InventoryWatcher.manualDump(false);
        while (KeyBindings.minimapZoomIn().consumeClick()) MiniMapConfig.stepZoom(1);
        while (KeyBindings.minimapZoomOut().consumeClick()) MiniMapConfig.stepZoom(-1);
        while (KeyBindings.toggleMinimap().consumeClick())
            MiniMapConfig.set(MiniMapConfig.Flag.ON, !MiniMapConfig.on(MiniMapConfig.Flag.ON));
        while (KeyBindings.openMap().consumeClick()) {
            if (mc.gui.screen() == null && mc.level != null) mc.gui.setScreen(new GuiMap());
        }
        while (KeyBindings.runHistory().consumeClick()) {
            if (mc.gui.screen() == null) GuiWelcome.openMenu(mc);
        }
        while (KeyBindings.run().consumeClick()) {
            // Ctrl too: with Num Lock on, some systems turn Shift + Numpad 7 into Home.
            boolean shift = InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                    || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT)
                    || InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)
                    || InputConstants.isKeyDown(InputConstants.KEY_RCONTROL);
            if (shift) RunTracker.end("manual");
            else RunTracker.startNew();
        }
    }

    private KeyActions() {}
}
