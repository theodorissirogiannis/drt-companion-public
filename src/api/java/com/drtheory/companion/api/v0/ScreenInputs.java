package com.drtheory.companion.api.v0;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * The input of one screen, for a module that hooks it: a module never touches the game's screen events. Every
 * callback runs under the failure guard; while the module is not active, or after a failure, the answer is the
 * neutral one ({@code true}: the screen handles the input as if the module were absent).
 */
public interface ScreenInputs {

    /** Decides a mouse press; {@code false} swallows it. */
    void allowClick(Click handler);

    /** Decides a mouse release; {@code false} swallows it. */
    void allowRelease(Click handler);

    /** Decides a drag; {@code false} swallows it. */
    void allowDrag(Drag handler);

    /** Decides a scroll; {@code false} swallows it. */
    void allowScroll(Scroll handler);

    /** Decides a key press; {@code false} swallows it. */
    void allowKey(Key handler);

    /** Decides a typed character; {@code false} swallows it. */
    void allowChar(Char handler);

    /** Observes a key press the screen has handled. */
    void afterKey(Key handler);

    /** Runs when the screen closes. */
    void onRemove(Runnable handler);

    /** A mouse press or release. */
    @FunctionalInterface
    interface Click {
        /** Whether the screen may handle the event. */
        boolean allow(Screen screen, MouseButtonEvent event);
    }

    /** A drag. */
    @FunctionalInterface
    interface Drag {
        /** Whether the screen may handle the drag. */
        boolean allow(Screen screen, MouseButtonEvent event, double dx, double dy);
    }

    /** A scroll. */
    @FunctionalInterface
    interface Scroll {
        /** Whether the screen may handle the scroll. */
        boolean allow(Screen screen, double mouseX, double mouseY, double horizontal, double vertical);
    }

    /** A key press. */
    @FunctionalInterface
    interface Key {
        /** Whether the screen may handle the key (for {@link #afterKey} the answer is ignored). */
        boolean allow(Screen screen, KeyEvent event);
    }

    /** A typed character. */
    @FunctionalInterface
    interface Char {
        /** Whether the screen may handle the character. */
        boolean allow(Screen screen, CharacterEvent event);
    }
}
