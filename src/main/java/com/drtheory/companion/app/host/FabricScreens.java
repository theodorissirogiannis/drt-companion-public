package com.drtheory.companion.app.host;

import com.drtheory.companion.api.v0.ScreenInputs;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.screens.Screen;

/** The Fabric side of {@link ScreenHooks}: the one place a module's screen input reaches the game's screen events. */
final class FabricScreens {

    /** Registers the host's single screen listener. */
    static void install(ScreenHooks hooks) {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> hooks.afterInit(screen));
    }

    /** The raw inputs of {@code screen}: each call registers one Fabric listener on that screen. */
    static ScreenInputs wire(Screen screen) {
        return new ScreenInputs() {
            @Override
            public void allowClick(Click h) {
                ScreenMouseEvents.allowMouseClick(screen).register(h::allow);
            }

            @Override
            public void allowRelease(Click h) {
                ScreenMouseEvents.allowMouseRelease(screen).register(h::allow);
            }

            @Override
            public void allowDrag(Drag h) {
                ScreenMouseEvents.allowMouseDrag(screen).register(h::allow);
            }

            @Override
            public void allowScroll(Scroll h) {
                ScreenMouseEvents.allowMouseScroll(screen).register(h::allow);
            }

            @Override
            public void allowKey(Key h) {
                ScreenKeyboardEvents.allowKeyPress(screen).register(h::allow);
            }

            @Override
            public void allowChar(Char h) {
                ScreenKeyboardEvents.allowCharType(screen).register(h::allow);
            }

            @Override
            public void afterKey(Key h) {
                ScreenKeyboardEvents.afterKeyPress(screen).register(h::allow);
            }

            @Override
            public void onRemove(Runnable h) {
                ScreenEvents.remove(screen).register(s -> h.run());
            }
        };
    }

    private FabricScreens() {}
}
