package com.drtheory.companion.ui;

import net.minecraft.client.Minecraft;

/**
 * The game's text input (SDL) for the mod's own text fields. Typed characters reach a screen only while text input is on, and
 * the game turns it on only for its own focused edit boxes; a mod field that has focus turns it on here, and off when it
 * loses focus. Cheap to call every frame: starting is a no-op while it is on, and stopping only stops what {@code owner}
 * started.
 */
public final class TextInput {

    private TextInput() {}

    /** Text input on while {@code owner} has a focused text field ({@code focused}), released by it otherwise. */
    public static void sync(Object owner, boolean focused) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) return;
        if (focused) mc.textInputManager().startTextInput(owner);
        else mc.textInputManager().stopTextInput(owner);
    }
}
